package ar.facture.sdk;

import java.math.BigDecimal;

/** Un renglón del comprobante. La API pide todos los campos. */
public final class InvoiceLine extends RequestObject<InvoiceLine> {
    public InvoiceLine(String description) {
        set("description", description);
    }

    public InvoiceLine quantity(BigDecimal quantity) {
        return set("quantity", quantity);
    }

    public InvoiceLine quantity(long quantity) {
        return set("quantity", quantity);
    }

    public InvoiceLine unitPrice(BigDecimal unitPrice) {
        return set("unitPrice", unitPrice);
    }

    public InvoiceLine unitPrice(long unitPrice) {
        return set("unitPrice", unitPrice);
    }

    /** Porcentaje de descuento, de 0 a 100. */
    public InvoiceLine discount(BigDecimal discount) {
        return set("discount", discount);
    }

    public InvoiceLine discount(long discount) {
        return set("discount", discount);
    }

    /** Porcentaje de IVA. En comprobantes C va 0. */
    public InvoiceLine ivaRate(BigDecimal ivaRate) {
        return set("ivaRate", ivaRate);
    }

    public InvoiceLine ivaRate(long ivaRate) {
        return set("ivaRate", ivaRate);
    }

    public InvoiceLine subtotal(BigDecimal subtotal) {
        return set("subtotal", subtotal);
    }

    public InvoiceLine subtotal(long subtotal) {
        return set("subtotal", subtotal);
    }
}
