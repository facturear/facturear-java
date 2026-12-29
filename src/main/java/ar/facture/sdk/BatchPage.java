package ar.facture.sdk;

import java.util.Collections;
import java.util.List;
import java.util.Map;

/** Una página de lotes. */
public final class BatchPage extends ApiObject {
    public BatchPage(Map<String, Object> raw) {
        super(raw);
    }

    /** Cada lote en resumen. Para ver sus facturas, usá {@link Batches#get}. */
    @SuppressWarnings("unchecked")
    public List<Map<String, Object>> getBatches() {
        return raw().get("batches") instanceof List ? (List<Map<String, Object>>) raw().get("batches") : Collections.emptyList();
    }

    public Pagination getPagination() {
        Map<String, Object> pagination = object("pagination");
        return new Pagination(pagination == null ? Collections.emptyMap() : pagination);
    }
}
