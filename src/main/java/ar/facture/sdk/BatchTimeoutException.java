package ar.facture.sdk;

/**
 * El lote no terminó en el tiempo pedido. La factura todavía puede salir autorizada: seguí el lote con
 * {@link Batches#waitFor(String)} y no la emitas de nuevo con otra clave.
 */
public class BatchTimeoutException extends FacturearException {
    private final String batchId;

    public BatchTimeoutException(String batchId, Throwable cause) {
        super("El lote " + batchId + " no terminó a tiempo. Seguilo con batches().waitFor() y no emitas la factura de nuevo: todavía puede salir autorizada.", cause);
        this.batchId = batchId;
    }

    public String getBatchId() {
        return batchId;
    }
}
