package ar.facture.sdk;

import java.util.Map;

/** Una factura dentro de un lote. */
public final class BatchItem extends ApiObject {
    public BatchItem(Map<String, Object> raw) {
        super(raw);
    }

    public String getId() {
        return string("id");
    }

    /** {@code pending}, {@code processing}, {@code completed} o {@code error}. */
    public String getStatus() {
        return string("status");
    }

    /** Posición en el pedido. */
    public Integer getOrder() {
        return integer("order");
    }

    /** La factura como se encoló. */
    public Map<String, Object> getRequestBody() {
        return object("requestBody");
    }

    /** El resultado, o null si todavía no hay. Para los rechazos, usá {@link Facturear#errorMessagesOf}. */
    public Map<String, Object> getResponseBody() {
        return object("responseBody");
    }

    public Map<String, Object> getCuit() {
        return object("cuit");
    }
}
