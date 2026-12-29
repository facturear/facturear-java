package ar.facture.sdk;

import java.util.Map;

/** La API respondió con un error. {@link #getCode()} es estable: usalo para decidir qué hacer. */
public class ApiException extends FacturearException {
    private final int status;
    private final String code;
    private final Map<String, Object> body;

    public ApiException(int status, String code, String message, Map<String, Object> body, String idempotencyKey) {
        super(message);
        this.status = status;
        this.code = code;
        this.body = body;
        this.idempotencyKey = idempotencyKey;
    }

    public int getStatus() {
        return status;
    }

    public String getCode() {
        return code;
    }

    /** Qué conviene hacer, en palabras de la API. Puede ser null. */
    public String getResolution() {
        return body.get("resolution") == null ? null : body.get("resolution").toString();
    }

    /** Errores de validación, o null si no hay. */
    public Object getDetails() {
        return body.get("details");
    }

    /** El cuerpo entero de la respuesta. Queda vacío si no era JSON. */
    public Map<String, Object> getBody() {
        return body;
    }
}
