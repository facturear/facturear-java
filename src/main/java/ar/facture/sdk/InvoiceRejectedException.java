package ar.facture.sdk;

import java.util.List;

/** ARCA rechazó la factura, o no pasó la validación. Corregila y mandala con una clave nueva. */
public class InvoiceRejectedException extends FacturearException {
    private final List<String> messages;
    private final String batchId;
    private final BatchItem item;

    public InvoiceRejectedException(List<String> messages, String batchId, BatchItem item) {
        super(messages.isEmpty() ? "La factura fue rechazada" : String.join("; ", messages));
        this.messages = messages;
        this.batchId = batchId;
        this.item = item;
    }

    public List<String> getMessages() {
        return messages;
    }

    public String getBatchId() {
        return batchId;
    }

    public BatchItem getItem() {
        return item;
    }
}
