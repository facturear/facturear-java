package ar.facture.sdk;

/** El período al que se refiere una nota de crédito o débito, en AAAAMMDD. */
public final class PeriodoAsoc extends RequestObject<PeriodoAsoc> {
    public PeriodoAsoc(String fchDesde, String fchHasta) {
        set("fchDesde", fchDesde);
        set("fchHasta", fchHasta);
    }
}
