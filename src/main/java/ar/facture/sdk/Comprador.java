package ar.facture.sdk;

import java.math.BigDecimal;

/** Uno de varios receptores del mismo comprobante. */
public final class Comprador extends RequestObject<Comprador> {
    public Comprador(int docTipo, long docNro, BigDecimal porcentaje) {
        set("docTipo", docTipo);
        set("docNro", docNro);
        set("porcentaje", porcentaje);
    }

    public Comprador(int docTipo, long docNro, long porcentaje) {
        set("docTipo", docTipo);
        set("docNro", docNro);
        set("porcentaje", porcentaje);
    }
}
