package ar.facture.sdk;

import java.util.List;
import java.util.Map;

/** Un lote de facturas. */
public final class Batch extends ApiObject {
    public Batch(Map<String, Object> raw) {
        super(raw);
    }

    public String getId() {
        return string("id");
    }

    /** {@code pending}, {@code processing}, {@code completed}, {@code completed_with_errors} o {@code error}. */
    public String getStatus() {
        return string("status");
    }

    public Integer getTotalItems() {
        return integer("totalItems");
    }

    public Integer getProcessedItems() {
        return integer("processedItems");
    }

    public Integer getSuccessfulItems() {
        return integer("successfulItems");
    }

    public Integer getFailedItems() {
        return integer("failedItems");
    }

    /** {@code production} o {@code homologation}. */
    public String getEnvironment() {
        return string("environment");
    }

    public List<BatchItem> getItems() {
        return objects("items", BatchItem::new);
    }

    public String getCreatedAt() {
        return string("createdAt");
    }

    public String getUpdatedAt() {
        return string("updatedAt");
    }
}
