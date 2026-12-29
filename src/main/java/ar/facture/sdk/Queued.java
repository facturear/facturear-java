package ar.facture.sdk;

import java.util.Map;

/** Un pedido aceptado y encolado. */
public class Queued extends ApiObject {
    public Queued(Map<String, Object> raw) {
        super(raw);
    }

    public String getStatus() {
        return string("status");
    }

    public String getBatchId() {
        return string("batchId");
    }

    public boolean isBatch() {
        return bool("batch");
    }

    public Integer getCount() {
        return integer("count");
    }

    public String getMessage() {
        return string("message");
    }

    /** La clave con la que se mandó. Guardala: reenviar con la misma no duplica la factura. */
    public String getIdempotencyKey() {
        return string("idempotencyKey");
    }

    /** true si es la respuesta guardada de un pedido anterior con la misma clave. */
    public boolean isReplayed() {
        return bool("replayed");
    }
}
