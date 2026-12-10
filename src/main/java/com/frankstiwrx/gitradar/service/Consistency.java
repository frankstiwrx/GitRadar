package com.frankstiwrx.gitradar.service;

import com.frankstiwrx.gitradar.model.DataStatus;

/** Verificações de consistência de uma coleta completa (a lista pode mudar durante a paginação). */
public final class Consistency {

    private Consistency() {
    }

    /** Tolerância: o maior entre 2 itens e 1% do esperado. */
    public static int tolerance(int expected) {
        return Math.max(2, (int) Math.ceil(expected * 0.01));
    }

    /**
     * @param expected contagem informada pela API (nulo = não verificável)
     * @return COMPLETE ou SUSPECT
     */
    public static DataStatus classify(int collected, Integer expected, int duplicatesDropped) {
        if (duplicatesDropped > 0) {
            return DataStatus.SUSPECT;
        }
        if (expected != null && Math.abs(collected - expected) > tolerance(expected)) {
            return DataStatus.SUSPECT;
        }
        return DataStatus.COMPLETE;
    }
}
