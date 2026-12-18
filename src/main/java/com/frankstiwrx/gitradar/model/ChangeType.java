package com.frankstiwrx.gitradar.model;

import com.frankstiwrx.gitradar.i18n.I18n;

/** Classificações neutras de alterações observadas entre duas coletas completas. */
public enum ChangeType {
    NEW_FOLLOWER("change_type.novo_seguidor"),
    FOLLOWER_REMOVED("change_type.seguidor_removido_da_lista"),
    NEW_FOLLOWING("change_type.nova_conta_seguida"),
    UNFOLLOWED("change_type.conta_nao_mais_seguida"),
    BECAME_MUTUAL("change_type.conexao_reciproca"),
    MUTUAL_BROKEN("common.reciprocidade_interrompida"),
    CONNECTION_RESTORED("change_type.conexao_restabelecida"),
    POSSIBLE_PATTERN("change_type.possivel_padrao_de_follow_unfollow");

    private final String label;

    ChangeType(String label) {
        this.label = label;
    }

    public String label() {
        return I18n.t(label);
    }
}
