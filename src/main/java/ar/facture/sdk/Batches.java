package ar.facture.sdk;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Lotes: toda factura que se emite por API pasa por uno. */
public final class Batches {
    static final Duration WAIT = Duration.ofSeconds(60);
    static final Duration POLL = Duration.ofSeconds(1);
    private static final String PATH = "/api/invoices/batches";
    private final Facturear client;

    Batches(Facturear client) {
        this.client = client;
    }

    public Batch get(String id) {
        return new Batch(client.json("GET", path(id), null, null));
    }

    public BatchPage list() {
        return list(null, null);
    }

    /** Los dos parámetros pueden ser null. */
    public BatchPage list(Integer page, Integer limit) {
        Map<String, Object> query = new LinkedHashMap<>();
        query.put("page", page);
        query.put("limit", limit);
        return new BatchPage(client.json("GET", PATH, query, null));
    }

    /** Agrega facturas a un lote que todavía no terminó. */
    public Queued add(String id, List<CreateInvoice> invoices) {
        return add(id, invoices, null);
    }

    public Queued add(String id, List<CreateInvoice> invoices, String idempotencyKey) {
        return new Queued(client.queue("PATCH", path(id), invoices, idempotencyKey));
    }

    /** Vuelve a encolar un ítem en error, con los mismos datos. Hasta 5 veces por ítem. */
    public RetryResult retryItem(String batchId, String itemId) {
        return new RetryResult(client.json("POST", path(batchId) + "/items/" + Facturear.segment(itemId) + "/retry", null, null));
    }

    /** Espera hasta 60 segundos a que el lote termine, con o sin errores. */
    public Batch waitFor(String id) {
        return waitFor(id, WAIT, POLL);
    }

    /**
     * @param wait cuánto esperar a que termine el lote
     * @param poll cada cuánto consultar
     * @throws BatchTimeoutException si no terminó en ese tiempo
     */
    public Batch waitFor(String id, Duration wait, Duration poll) {
        long deadline = System.nanoTime() + wait.toNanos();
        while (true) {
            Batch batch = get(id);
            if (!"pending".equals(batch.getStatus()) && !"processing".equals(batch.getStatus())) return batch;
            long left = (deadline - System.nanoTime()) / 1_000_000;
            if (left <= 0) throw new BatchTimeoutException(id, null);
            try {
                Thread.sleep(Math.min(poll.toMillis(), left));
            } catch (InterruptedException cause) {
                Thread.currentThread().interrupt();
                throw new BatchTimeoutException(id, cause);
            }
        }
    }

    Invoice firstInvoice(Queued queued, Duration wait, Duration poll) {
        try {
            Batch batch = waitFor(queued.getBatchId(), wait, poll);
            if (batch.getItems().isEmpty()) throw new FacturearException("El lote " + batch.getId() + " no tiene facturas");
            BatchItem item = batch.getItems().get(0);
            Object invoiceId = item.getResponseBody() == null ? null : item.getResponseBody().get("invoiceId");
            if (!"completed".equals(item.getStatus()) || !(invoiceId instanceof String)) {
                throw new InvoiceRejectedException(Facturear.errorMessagesOf(item), batch.getId(), item);
            }
            return client.invoices().get((String) invoiceId);
        } catch (FacturearException e) {
            // La factura ya está encolada: quien reintente necesita la clave con la que se mandó
            e.idempotencyKey = queued.getIdempotencyKey();
            throw e;
        }
    }

    private static String path(String id) {
        return PATH + "/" + Facturear.segment(id);
    }
}
