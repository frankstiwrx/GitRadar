# Integração com a API do GitHub (v0.2.0)

Base: `https://api.github.com` (REST, somente leitura — apenas GET).
Cabeçalhos: `Accept: application/vnd.github+json`, `X-GitHub-Api-Version: 2022-11-28`, `User-Agent: GitRadar/<versão>`.

## Endpoints
`/users/{u}`, `/users/{u}/repos` (type=owner), `/users/{u}/followers`, `/users/{u}/following`,
`/repos/{o}/{r}`, `/repos/{o}/{r}/languages`, `/users/{u}/events/public`.

## Comportamento
- **Paginação**: `per_page=100` e cabeçalho `Link rel="next"`. Duplicatas entre páginas são descartadas pelo id numérico.
  Falha em página posterior → `PagedResult.complete == false` (motivo e causa preenchidos); `requireComplete()` lança exceção.
  Lista vazia completa ≠ consulta que falhou.
- **Limites**: lê `x-ratelimit-*`; se esgotado e a espera excede 30 s, falha com `RateLimitException` sem enviar a requisição.
  `retry-after` (limite secundário) é respeitado. No máximo 3 tentativas por requisição (rede, 5xx, limite curto).
- **Segurança**: o token (`GITHUB_TOKEN`, opcional) só é enviado à mesma origem da URL base (inclusive em paginação e
  redirecionamentos, que são seguidos manualmente). Cabeçalhos de autenticação nunca são registrados.
- **Cache**: ETag em memória (até 256 URLs); respostas 304 não consomem o limite primário.
- **Cancelamento**: `CancellationToken` aborta a requisição em andamento e as esperas.

## Limitações da API
- Sem autenticação: 60 requisições/hora; com token: 5.000/hora.
- Eventos públicos: no máximo ~300 eventos / 10 páginas, janela recente (≈30 dias); **não** representam todas as contribuições.
- Listas de seguidores podem mudar durante a paginação (itens repetidos ou omitidos); por isso há deduplicação e o estado "completo".
- Bytes de linguagens não são linhas de código.
