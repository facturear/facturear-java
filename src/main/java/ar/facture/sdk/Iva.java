package ar.facture.sdk;

import java.math.BigDecimal;

/** IVA de una alícuota. El {@code id} es el código de ARCA, ver {@link IvaRate}. */
public final class Iva extends RequestObject<Iva> {
    public Iva(int id, BigDecimal baseImp, BigDecimal importe) {
        set("id", id);
        set("baseImp", baseImp);
        set("importe", importe);
    }

    public Iva(int id, long baseImp, long importe) {
        set("id", id);
        set("baseImp", baseImp);
        set("importe", importe);
    }
}
