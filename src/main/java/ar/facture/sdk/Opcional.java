package ar.facture.sdk;

/** Un dato opcional de ARCA, por ejemplo el CBU en una Factura de Crédito MiPyME. */
public final class Opcional extends RequestObject<Opcional> {
    public Opcional(String id, String valor) {
        set("id", id);
        set("valor", valor);
    }
}
