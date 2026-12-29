package ar.facture.sdk;

import java.math.BigDecimal;
import java.util.Map;

/** Un comprobante emitido. */
public final class Invoice extends ApiObject {
    public Invoice(Map<String, Object> raw) {
        super(raw);
    }

    public String getId() {
        return string("id");
    }

    /** {@code production} o {@code homologation}. */
    public String getEnvironment() {
        return string("environment");
    }

    /** {@code success}, {@code error} o {@code processing}. */
    public String getStatus() {
        return string("status");
    }

    public BigDecimal getAmount() {
        return decimal("amount");
    }

    public Integer getVoucherNumber() {
        return integer("voucherNumber");
    }

    public Integer getPtoVta() {
        return integer("ptoVta");
    }

    /** Código de ARCA, ver {@link InvoiceType}. */
    public Integer getInvoiceType() {
        return integer("invoiceType");
    }

    public String getDescription() {
        return string("description");
    }

    public String getErrorMessage() {
        return string("errorMessage");
    }

    /** Lo que se mandó a ARCA. */
    public Map<String, Object> getFeCAEReq() {
        return object("feCAEReq");
    }

    /** Lo que respondió ARCA. Para el CAE, usá {@link Facturear#caeOf}. */
    public Map<String, Object> getFeCabResp() {
        return object("feCabResp");
    }

    /** El CUIT emisor; el número está en {@code number}. */
    public Map<String, Object> getCuit() {
        return object("cuit");
    }

    /** Id de la nota de crédito que la anuló, si hay una (solo en {@link Invoices#list}). */
    public String getVoidedBy() {
        return string("voidedBy");
    }

    public String getCreatedAt() {
        return string("createdAt");
    }

    public String getUpdatedAt() {
        return string("updatedAt");
    }
}
