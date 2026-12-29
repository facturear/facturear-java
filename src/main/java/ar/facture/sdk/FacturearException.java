package ar.facture.sdk;

/** Base de todos los errores del SDK. */
public class FacturearException extends RuntimeException {
    /** La completa {@link Batches#firstInvoice} cuando la factura ya se encoló. */
    String idempotencyKey;

    public FacturearException(String message) {
        super(message);
    }

    public FacturearException(String message, Throwable cause) {
        super(message, cause);
    }

    /** La clave del pedido, si llevaba una. Reintentá con la misma: con otra saldría una segunda factura. */
    public String getIdempotencyKey() {
        return idempotencyKey;
    }
}
