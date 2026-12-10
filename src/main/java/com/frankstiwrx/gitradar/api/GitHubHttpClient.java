package com.frankstiwrx.gitradar.api;

import com.frankstiwrx.gitradar.app.AppInfo;
import com.frankstiwrx.gitradar.exception.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;

/**
 * Cliente HTTP somente leitura (apenas GET) para a API REST do GitHub.
 *
 * <ul>
 *   <li>Credenciais só são enviadas a destinos da mesma origem (esquema, host, porta) da URL base.</li>
 *   <li>Redirecionamentos são seguidos manualmente, apenas para a mesma origem.</li>
 *   <li>Respeita limites primário e secundário, com esperas e tentativas limitadas.</li>
 *   <li>Usa ETag (requisições condicionais não consomem o limite) com cache em memória limitado.</li>
 *   <li>Nunca registra cabeçalhos de autenticação.</li>
 * </ul>
 */
public final class GitHubHttpClient {

    private static final Logger LOG = LoggerFactory.getLogger(GitHubHttpClient.class);
    private static final int MAX_REDIRECTS = 3;
    private static final int CACHE_SIZE = 256;

    private final HttpClient http;
    private final URI base;
    private volatile String token;
    private final Duration timeout;
    private final RetryPolicy retry;
    private final Sleeper sleeper;
    private final RateLimitTracker tracker;
    private final Map<URI, HttpResult> etagCache = new LinkedHashMap<>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<URI, HttpResult> eldest) {
            return size() > CACHE_SIZE;
        }
    };

    public GitHubHttpClient(URI base, String token, Duration timeout, RetryPolicy retry,
                            Sleeper sleeper, RateLimitTracker tracker) {
        this.base = base;
        this.token = token == null || token.isBlank() ? null : token.trim();
        this.timeout = timeout;
        this.retry = retry;
        this.sleeper = sleeper;
        this.tracker = tracker;
        this.http = HttpClient.newBuilder()
                .connectTimeout(timeout)
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
    }

    public URI baseUri() {
        return base;
    }

    public RateLimitTracker rateLimits() {
        return tracker;
    }

    /** Define (ou remove, com nulo) o token apenas em memória, para esta sessão. Nunca é gravado nem registrado. */
    public void setSessionToken(String newToken) {
        this.token = newToken == null || newToken.isBlank() ? null : newToken.trim();
    }

    /** Descarta as respostas em cache (ETag); a próxima consulta busca os dados novamente. */
    public void clearCache() {
        synchronized (etagCache) {
            etagCache.clear();
        }
    }

    public boolean isAuthenticated() {
        return token != null;
    }

    /** Verifica se o URI pertence à mesma origem da API configurada. */
    public boolean isTrusted(URI uri) {
        return uri != null && uri.getScheme() != null && uri.getHost() != null
                && uri.getScheme().equalsIgnoreCase(base.getScheme())
                && uri.getHost().equalsIgnoreCase(base.getHost())
                && port(uri) == port(base)
                && uri.getUserInfo() == null;
    }

    private static int port(URI u) {
        if (u.getPort() != -1) {
            return u.getPort();
        }
        return "https".equalsIgnoreCase(u.getScheme()) ? 443 : 80;
    }

    /** Executa um GET com tratamento de limites, erros e novas tentativas limitadas. */
    public HttpResult get(URI uri, CancellationToken cancel) {
        URI current = uri;
        int attempts = 0;
        int redirects = 0;
        while (true) {
            cancel.throwIfCancelled();
            if (!isTrusted(current)) {
                throw new UntrustedDestinationException(
                        "Destino não confiável recusado: " + current.getScheme() + "://" + current.getHost());
            }
            awaitPrimaryLimit(cancel);

            HttpResponse<String> resp;
            try {
                resp = send(current, cancel);
            } catch (IOException e) {
                attempts++;
                boolean timeout = e instanceof HttpTimeoutException;
                if (attempts >= retry.maxAttempts()) {
                    throw new NetworkException(timeout
                            ? "Tempo esgotado ao consultar o GitHub."
                            : "Falha de conexão com o GitHub.", 0, timeout, e);
                }
                LOG.warn("Falha de rede ({}), nova tentativa {}/{}", e.getClass().getSimpleName(), attempts, retry.maxAttempts());
                sleeper.sleep(retry.backoff(attempts), cancel);
                continue;
            }

            RateLimit.from(resp.headers()).ifPresent(tracker::update);
            int status = resp.statusCode();
            LOG.debug("GET {} -> {}", current.getPath(), status);

            if (status == 304) {
                HttpResult cached = cached(current);
                if (cached != null) {
                    return new HttpResult(current, 200, cached.headers(), cached.body(), true);
                }
                throw new InvalidResponseException("Resposta 304 sem cache correspondente.");
            }
            if (status >= 200 && status < 300) {
                HttpResult result = new HttpResult(current, status, resp.headers(), resp.body(), false);
                if (resp.headers().firstValue("etag").isPresent()) {
                    synchronized (etagCache) {
                        etagCache.put(current, result);
                    }
                }
                return result;
            }
            if (status == 301 || status == 302 || status == 307 || status == 308) {
                final URI from = current;
                URI target = resp.headers().firstValue("location").map(l -> safeResolve(from, l)).orElse(null);
                if (target == null || !isTrusted(target) || ++redirects > MAX_REDIRECTS) {
                    throw new UntrustedDestinationException("Redirecionamento recusado pela API.");
                }
                current = target;
                continue;
            }
            switch (status) {
                case 401 -> throw new AuthenticationException(token == null
                        ? "A API exigiu autenticação. Defina GITHUB_TOKEN com um token válido."
                        : "Token do GitHub inválido ou expirado.");
                case 404 -> throw new NotFoundException("Recurso não encontrado ou não público.");
                case 403, 429 -> {
                    Duration wait = handleLimitOrDenied(resp, status);
                    attempts++;
                    if (attempts >= retry.maxAttempts()) {
                        throw limitException(resp, status);
                    }
                    LOG.warn("Limite de requisições; aguardando {}s ({}/{})", wait.toSeconds(), attempts, retry.maxAttempts());
                    sleeper.sleep(wait, cancel);
                }
                default -> {
                    if (status >= 500) {
                        attempts++;
                        if (attempts >= retry.maxAttempts()) {
                            throw new NetworkException("O GitHub está indisponível (HTTP " + status + ").", status, false, null);
                        }
                        LOG.warn("Erro de servidor HTTP {}, nova tentativa {}/{}", status, attempts, retry.maxAttempts());
                        sleeper.sleep(retry.backoff(attempts), cancel);
                    } else {
                        throw new GitHubApiException("Requisição recusada pela API (HTTP " + status + "): "
                                + apiMessage(resp.body()), status);
                    }
                }
            }
        }
    }

    private HttpResult cached(URI uri) {
        synchronized (etagCache) {
            return etagCache.get(uri);
        }
    }

    private HttpResponse<String> send(URI uri, CancellationToken cancel) throws IOException {
        HttpRequest.Builder b = HttpRequest.newBuilder(uri)
                .GET()
                .timeout(timeout)
                .header("Accept", "application/vnd.github+json")
                .header("X-GitHub-Api-Version", "2022-11-28")
                .header("User-Agent", "GitRadar/" + AppInfo.version());
        if (token != null) {
            b.header("Authorization", "Bearer " + token);   // origem já validada por isTrusted
        }
        HttpResult cached = cached(uri);
        if (cached != null) {
            cached.headers().firstValue("etag").ifPresent(e -> b.header("If-None-Match", e));
        }
        CompletableFuture<HttpResponse<String>> future =
                http.sendAsync(b.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        Runnable unregister = cancel.onCancel(() -> future.cancel(true));
        try {
            return future.get();
        } catch (CancellationException e) {
            throw new OperationCancelledException();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            future.cancel(true);
            throw new OperationCancelledException();
        } catch (ExecutionException e) {
            if (cancel.isCancelled()) {
                throw new OperationCancelledException();
            }
            Throwable c = e.getCause();
            if (c instanceof IOException io) {
                throw io;
            }
            throw new IOException("Falha inesperada na requisição.", c);
        } finally {
            unregister.run();
        }
    }

    /** Antes de enviar: se o limite primário já está esgotado, espera (se curto) ou falha sem consumir requisição. */
    private void awaitPrimaryLimit(CancellationToken cancel) {
        Optional<RateLimit> rl = tracker.core();
        if (rl.isPresent() && rl.get().isExhausted() && rl.get().resetAt().isAfter(Instant.now())) {
            Duration wait = Duration.between(Instant.now(), rl.get().resetAt()).plusSeconds(1);
            if (wait.compareTo(retry.maxWait()) > 0) {
                throw new RateLimitException("Limite de requisições da API esgotado. Renova em "
                        + rl.get().resetAt() + ".", 403, rl.get().resetAt(), false);
            }
            sleeper.sleep(wait, cancel);
        }
    }

    /** Decide a espera para 403/429; lança se não for limite ou se a espera for excessiva. */
    private Duration handleLimitOrDenied(HttpResponse<String> resp, int status) {
        Optional<Long> retryAfter = resp.headers().firstValue("retry-after").flatMap(GitHubHttpClient::seconds);
        Optional<RateLimit> rl = RateLimit.from(resp.headers());
        boolean primary = rl.isPresent() && rl.get().isExhausted();
        boolean secondary = retryAfter.isPresent() || (!primary && mentionsLimit(resp.body())) || status == 429;
        if (!primary && !secondary) {
            throw new AccessDeniedException("Acesso negado pelo GitHub: " + apiMessage(resp.body()));
        }
        Duration wait;
        if (retryAfter.isPresent()) {
            wait = Duration.ofSeconds(retryAfter.get());
        } else if (primary) {
            wait = Duration.between(Instant.now(), rl.get().resetAt()).plusSeconds(1);
        } else {
            wait = Duration.ofSeconds(60);   // orientação da documentação para limite secundário sem retry-after
        }
        if (wait.isNegative()) {
            wait = Duration.ZERO;
        }
        if (wait.compareTo(retry.maxWait()) > 0) {
            throw limitException(resp, status);
        }
        return wait;
    }

    private RateLimitException limitException(HttpResponse<String> resp, int status) {
        Optional<Long> retryAfter = resp.headers().firstValue("retry-after").flatMap(GitHubHttpClient::seconds);
        Optional<RateLimit> rl = RateLimit.from(resp.headers());
        boolean primary = rl.isPresent() && rl.get().isExhausted();
        Instant at = retryAfter.map(s -> Instant.now().plusSeconds(s))
                .orElseGet(() -> primary ? rl.get().resetAt() : null);
        return new RateLimitException(primary
                ? "Limite de requisições da API atingido. Tente novamente após " + at + "."
                : "O GitHub pediu para reduzir o ritmo das requisições (limite secundário).",
                status, at, !primary);
    }

    private static Optional<Long> seconds(String s) {
        try {
            return Optional.of(Math.max(0, Long.parseLong(s.trim())));
        } catch (NumberFormatException e) {
            return Optional.empty();
        }
    }

    private static boolean mentionsLimit(String body) {
        String b = body == null ? "" : body.toLowerCase();
        return b.contains("rate limit") || b.contains("abuse");
    }

    private static URI safeResolve(URI from, String location) {
        try {
            return from.resolve(location);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /** Extrai o campo "message" de um erro da API (truncado); nunca devolve o corpo bruto. */
    private static String apiMessage(String body) {
        try {
            var node = com.frankstiwrx.gitradar.util.Json.mapper().readTree(body);
            String m = node.path("message").asText("");
            return m.length() > 200 ? m.substring(0, 200) : m;
        } catch (Exception e) {
            return "";
        }
    }
}
