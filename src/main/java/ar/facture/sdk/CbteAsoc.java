package ar.facture.sdk;

/** Un comprobante asociado. */
public final class CbteAsoc extends RequestObject<CbteAsoc> {
    public CbteAsoc(int tipo, int ptoVta, long nro) {
        set("tipo", tipo);
        set("ptoVta", ptoVta);
        set("nro", nro);
    }

    public CbteAsoc cuit(String cuit) {
        return set("cuit", cuit);
    }

    /** AAAAMMDD. */
    public CbteAsoc cbteFch(String cbteFch) {
        return set("cbteFch", cbteFch);
    }
}
