package com.frankstiwrx.gitradar.analytics;

import com.frankstiwrx.gitradar.model.AccountRef;

import java.util.List;

/**
 * Relações entre as listas de seguidores e de contas seguidas (comparadas pelo id numérico estável).
 * As categorias derivadas só existem quando AMBAS as listas estão completas ({@link #definitive()}).
 *
 * @param mutual           seguidores ∩ seguindo
 * @param notFollowingBack seguindo − seguidores (contas seguidas que não aparecem entre os seguidores)
 * @param notReciprocated  seguidores − seguindo (seguidores que o perfil não segue)
 */
public record ConnectionAnalysis(boolean definitive, List<AccountRef> followers, List<AccountRef> following,
                                 List<AccountRef> mutual, List<AccountRef> notFollowingBack,
                                 List<AccountRef> notReciprocated) {

    public enum Category {
        FOLLOWERS("Seguidores"), FOLLOWING("Seguindo"), MUTUAL("Conexões mútuas"),
        NOT_FOLLOWING_BACK("Não seguem de volta"), NOT_RECIPROCATED("Não retribuídos");

        private final String label;

        Category(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }

        public boolean derived() {
            return this == MUTUAL || this == NOT_FOLLOWING_BACK || this == NOT_RECIPROCATED;
        }
    }

    public List<AccountRef> of(Category c) {
        return switch (c) {
            case FOLLOWERS -> followers;
            case FOLLOWING -> following;
            case MUTUAL -> mutual;
            case NOT_FOLLOWING_BACK -> notFollowingBack;
            case NOT_RECIPROCATED -> notReciprocated;
        };
    }
}
