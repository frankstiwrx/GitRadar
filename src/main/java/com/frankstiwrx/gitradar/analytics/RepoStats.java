package com.frankstiwrx.gitradar.analytics;

import com.frankstiwrx.gitradar.model.RepoInfo;

import java.util.List;
import java.util.Map;

/**
 * Indicadores agregados de repositórios. Estrelas e forks são mantidos separados entre repositórios
 * originais e forks. Estas são estrelas dos REPOSITÓRIOS, não estrelas recebidas pelo perfil.
 *
 * @param unknownCounters repositórios cujos contadores de estrelas/forks não vieram na resposta
 */
public record RepoStats(int total, int originals, int forks, int archived,
                        long starsOriginals, long starsForks, long forksReceivedOriginals, long forksReceivedForks,
                        int unknownCounters, Map<String, Integer> primaryLanguages,
                        List<RepoInfo> mostPopular, List<RepoInfo> recentlyUpdated) {

    public long starsTotal() {
        return starsOriginals + starsForks;
    }

    public long forksReceivedTotal() {
        return forksReceivedOriginals + forksReceivedForks;
    }
}
