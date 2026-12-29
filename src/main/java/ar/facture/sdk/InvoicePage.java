package ar.facture.sdk;

import java.util.Collections;
import java.util.List;
import java.util.Map;

/** Una página de facturas. */
public final class InvoicePage extends ApiObject {
    public InvoicePage(Map<String, Object> raw) {
        super(raw);
    }

    public List<Invoice> getInvoices() {
        return objects("invoices", Invoice::new);
    }

    public Pagination getPagination() {
        Map<String, Object> pagination = object("pagination");
        return new Pagination(pagination == null ? Collections.emptyMap() : pagination);
    }
}
