package com.frankstiwrx.gitradar.service;

import com.frankstiwrx.gitradar.api.CancellationToken;
import com.frankstiwrx.gitradar.api.PagedResult;
import com.frankstiwrx.gitradar.api.RateLimitTracker;
import com.frankstiwrx.gitradar.model.*;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BiFunction;

/** GitHubService de teste, com contadores de chamadas e comportamento configurável. */
public class StubGitHub implements GitHubService {
    public final AtomicInteger userCalls = new AtomicInteger(), repoCalls = new AtomicInteger(),
            followerCalls = new AtomicInteger(), followingCalls = new AtomicInteger(), languageCalls = new AtomicInteger();
    public volatile BiFunction<String, CancellationToken, GitHubUser> user = (u, c) -> { throw new UnsupportedOperationException(); };
    public volatile BiFunction<String, CancellationToken, PagedResult<RepoInfo>> repos = (u, c) -> complete(List.of());
    public volatile BiFunction<String, CancellationToken, PagedResult<AccountRef>> followers = (u, c) -> complete(List.of());
    public volatile BiFunction<String, CancellationToken, PagedResult<AccountRef>> following = (u, c) -> complete(List.of());
    public volatile BiFunction<String, CancellationToken, LanguageBreakdown> languages = (r, c) -> new LanguageBreakdown(java.util.Map.of());
    public final RateLimitTracker tracker = new RateLimitTracker();

    public static <T> PagedResult<T> complete(List<T> items) {
        return new PagedResult<>(items, true, 1, 0, null, null);
    }

    public static <T> PagedResult<T> partial(List<T> items, String reason) {
        return new PagedResult<>(items, false, 1, 0, reason, new RuntimeException(reason));
    }

    public GitHubUser getUser(String u, CancellationToken c) { userCalls.incrementAndGet(); return user.apply(u, c); }
    public PagedResult<RepoInfo> listRepositories(String u, CancellationToken c) { repoCalls.incrementAndGet(); return repos.apply(u, c); }
    public PagedResult<AccountRef> listFollowers(String u, CancellationToken c) { followerCalls.incrementAndGet(); return followers.apply(u, c); }
    public PagedResult<AccountRef> listFollowing(String u, CancellationToken c) { followingCalls.incrementAndGet(); return following.apply(u, c); }
    public RepoInfo getRepository(String o, String r, CancellationToken c) { throw new UnsupportedOperationException(); }
    public LanguageBreakdown getLanguages(String o, String r, CancellationToken c) { languageCalls.incrementAndGet(); return languages.apply(o + "/" + r, c); }
    public PagedResult<PublicEvent> listPublicEvents(String u, CancellationToken c) { throw new UnsupportedOperationException(); }
    public RateLimitTracker rateLimits() { return tracker; }
}
