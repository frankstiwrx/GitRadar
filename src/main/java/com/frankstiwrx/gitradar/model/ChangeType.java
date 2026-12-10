package com.frankstiwrx.gitradar.model;

/** Classificações neutras de alterações observadas entre duas coletas completas. */
public enum ChangeType {
    NEW_FOLLOWER("Novo seguidor"),
    FOLLOWER_REMOVED("Seguidor removido da lista"),
    NEW_FOLLOWING("Nova conta seguida"),
    UNFOLLOWED("Conta não mais seguida"),
    BECAME_MUTUAL("Conexão recíproca"),
    MUTUAL_BROKEN("Reciprocidade interrompida"),
    CONNECTION_RESTORED("Conexão restabelecida"),
    POSSIBLE_PATTERN("Possível padrão de follow/unfollow");

    private final String label;

    ChangeType(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
