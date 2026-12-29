package ar.facture.sdk;

import java.math.BigDecimal;

/** Otro tributo de ARCA, por ejemplo una percepción. {@code alic} es el porcentaje. */
public final class Tributo extends RequestObject<Tributo> {
    public Tributo(int id, String desc, BigDecimal baseImp, BigDecimal alic, BigDecimal importe) {
        set("id", id);
        set("desc", desc);
        set("baseImp", baseImp);
        set("alic", alic);
        set("importe", importe);
    }

    public Tributo(int id, String desc, long baseImp, long alic, long importe) {
        set("id", id);
        set("desc", desc);
        set("baseImp", baseImp);
        set("alic", alic);
        set("importe", importe);
    }
}
