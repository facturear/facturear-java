package ar.facture.sdk;

/** No hubo respuesta: se cortó la conexión o se acabó el tiempo. */
public class ConnectionException extends FacturearException {
    public ConnectionException(String message, String idempotencyKey, Throwable cause) {
        super(message, cause);
        this.idempotencyKey = idempotencyKey;
    }
}
