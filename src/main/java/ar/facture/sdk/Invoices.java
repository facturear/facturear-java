package ar.facture.sdk;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Facturas, notas de crédito y notas de débito. */
public final class Invoices {
    private static final String PATH = "/api/invoices";
    private final Facturear client;

    Invoices(Facturear client) {
        this.client = client;
    }

    /** Encola una factura. Responde enseguida, antes que ARCA: el resultado llega al lote o por webhook. */
    public Queued create(CreateInvoice invoice) {
        return create(invoice, null);
    }

    /** @param idempotencyKey una clave por factura; si es null, el SDK genera un UUID */
    public Queued create(CreateInvoice invoice, String idempotencyKey) {
        return new Queued(client.queue("POST", PATH, invoice, idempotencyKey));
    }

    /** Encola de 1 a 500 facturas en un lote. */
    public Queued createBatch(List<CreateInvoice> invoices) {
        return createBatch(invoices, null);
    }

    /** @param idempotencyKey vale para el lote entero */
    public Queued createBatch(List<CreateInvoice> invoices, String idempotencyKey) {
        return new Queued(client.queue("POST", PATH, invoices, idempotencyKey));
    }

    /**
     * Emite una factura y espera a ARCA hasta 60 segundos.
     *
     * @throws InvoiceRejectedException si ARCA la rechazó
     * @throws BatchTimeoutException si tarda más: la factura todavía puede salir autorizada
     */
    public Invoice createAndWait(CreateInvoice invoice) {
        return createAndWait(invoice, null);
    }

    public Invoice createAndWait(CreateInvoice invoice, String idempotencyKey) {
        return createAndWait(invoice, idempotencyKey, Batches.WAIT, Batches.POLL);
    }

    /**
     * @param wait cuánto esperar a que termine el lote
     * @param poll cada cuánto consultar
     */
    public Invoice createAndWait(CreateInvoice invoice, String idempotencyKey, Duration wait, Duration poll) {
        return client.batches().firstInvoice(create(invoice, idempotencyKey), wait, poll);
    }

    public InvoicePage list() {
        return list(new ListInvoicesParams());
    }

    public InvoicePage list(ListInvoicesParams params) {
        return new InvoicePage(client.json("GET", PATH, params.fields(), null));
    }

    public Invoice get(String id) {
        return new Invoice(client.json("GET", path(id), null, null));
    }

    /** El PDF del comprobante. */
    public byte[] pdf(String id) {
        return client.request("GET", path(id) + "/pdf", Collections.singletonMap("download", true), null, null, "application/pdf").getBody();
    }

    /** La respuesta de ARCA en XML. */
    public String xml(String id) {
        ApiResponse response = client.request("GET", path(id) + "/xml", null, null, null, "application/xml");
        return new String(response.getBody(), StandardCharsets.UTF_8);
    }

    /** Manda el PDF por mail, a entre 1 y 5 direcciones. */
    public EmailResult email(String id, List<String> to) {
        return email(id, to, null);
    }

    /** @param message texto que acompaña al PDF; puede ser null */
    public EmailResult email(String id, List<String> to, String message) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("to", to);
        if (message != null) body.put("message", message);
        return new EmailResult(client.json("POST", path(id) + "/email", null, body));
    }

    /** Anula la factura entera con una nota de crédito. En producción no se puede deshacer. */
    public QueuedCreditNote voidInvoice(String id) {
        return voidInvoice(id, null);
    }

    public QueuedCreditNote voidInvoice(String id, String idempotencyKey) {
        return new QueuedCreditNote(client.queue("POST", path(id) + "/credit-note", null, idempotencyKey));
    }

    /** Anula la factura y espera la nota de crédito autorizada. */
    public Invoice voidAndWait(String id) {
        return voidAndWait(id, null);
    }

    public Invoice voidAndWait(String id, String idempotencyKey) {
        return voidAndWait(id, idempotencyKey, Batches.WAIT, Batches.POLL);
    }

    public Invoice voidAndWait(String id, String idempotencyKey, Duration wait, Duration poll) {
        return client.batches().firstInvoice(voidInvoice(id, idempotencyKey), wait, poll);
    }

    private static String path(String id) {
        return PATH + "/" + Facturear.segment(id);
    }
}
