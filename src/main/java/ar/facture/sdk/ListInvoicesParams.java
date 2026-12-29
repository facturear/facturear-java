package ar.facture.sdk;

/** Filtros para buscar facturas. Todos son opcionales. */
public final class ListInvoicesParams extends RequestObject<ListInvoicesParams> {
    public ListInvoicesParams page(int page) {
        return set("page", page);
    }

    /** De 1 a 100. */
    public ListInvoicesParams limit(int limit) {
        return set("limit", limit);
    }

    /** {@code success}, {@code error} o {@code processing}. */
    public ListInvoicesParams status(String status) {
        return set("status", status);
    }

    public ListInvoicesParams cuit(String cuit) {
        return set("cuit", cuit);
    }

    public ListInvoicesParams cuitId(String cuitId) {
        return set("cuitId", cuitId);
    }

    /** Número de comprobante, sin el punto de venta. */
    public ListInvoicesParams comprobante(long comprobante) {
        return set("comprobante", comprobante);
    }

    /** Código de ARCA, ver {@link InvoiceType}. */
    public ListInvoicesParams tipo(int tipo) {
        return set("tipo", tipo);
    }

    public ListInvoicesParams receptor(String receptor) {
        return set("receptor", receptor);
    }

    public ListInvoicesParams search(String search) {
        return set("search", search);
    }
}
