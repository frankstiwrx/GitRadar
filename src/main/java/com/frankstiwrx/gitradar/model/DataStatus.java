package com.frankstiwrx.gitradar.model;

/** Estado de completude de um conjunto de dados de um snapshot (avaliado por conjunto). */
public enum DataStatus {
    /** Coleta íntegra e consistente: pode ser usada em comparações. */
    COMPLETE,
    /** Coleta terminou mas há inconsistência (contagem divergente, duplicatas): não gera eventos definitivos. */
    SUSPECT,
    /** Coleta interrompida (limite, falha de página, cancelamento): itens descartados. */
    PARTIAL,
    /** Consulta falhou. */
    FAILED,
    /** Não coletado (ex.: linguagens sob demanda). */
    NOT_COLLECTED;

    public boolean usable() {
        return this == COMPLETE;
    }
}
