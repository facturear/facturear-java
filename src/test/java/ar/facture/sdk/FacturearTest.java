package ar.facture.sdk;

import static org.junit.jupiter.api.Assertions.*;

import com.sun.net.httpserver.HttpServer;
import java.math.BigDecimal;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

/** Corre contra src/test/mock_server.py o la URL de FACTUREAR_TEST_BASE_URL. */
class FacturearTest {
    static final String BASE_URL = System.getenv().getOrDefault("FACTUREAR_TEST_BASE_URL", "http://127.0.0.1:8765");
    static final Duration WAIT = Duration.ofSeconds(60);
    static final Duration POLL = Duration.ofMillis(10);

    final Facturear api = client("test_sk_mock").build();

    static Facturear.Builder client(String apiKey) {
        return Facturear.builder().apiKey(apiKey).baseUrl(BASE_URL);
    }

    Invoice issue(CreateInvoice invoice) {
        return api.invoices().createAndWait(invoice, null, WAIT, POLL);
    }

    @Test
    void emiteYEsperaElCae() {
        Invoice invoice = issue(new CreateInvoice(15000).description("Clase de guitarra"));
        assertEquals("success", invoice.getStatus());
        assertEquals(new Cae("75123456789012", "20270110"), Facturear.caeOf(invoice).orElseThrow());
        assertEquals(invoice, api.invoices().get(invoice.getId()));
    }

    @Test
    void laMismaClaveNoDuplicaLaFactura() {
        String key = UUID.randomUUID().toString();
        Queued first = api.invoices().create(new CreateInvoice(100), key);
        Queued second = api.invoices().create(new CreateInvoice(100), key);
        assertEquals(first.getBatchId(), second.getBatchId());
        assertFalse(first.isReplayed());
        assertTrue(second.isReplayed());
        assertEquals(key, second.getIdempotencyKey());
        ApiException error = assertThrows(ApiException.class, () -> api.invoices().create(new CreateInvoice(200), key));
        assertEquals(422, error.getStatus());
        assertEquals("IDEMPOTENCY_KEY_REUSED", error.getCode());
        assertEquals(key, error.getIdempotencyKey());
    }

    @Test
    void reintentaUn503Un429YUnCorteSinDuplicar() {
        assertFalse(api.invoices().create(new CreateInvoice(1).description("flaky")).isReplayed());
        assertFalse(api.invoices().create(new CreateInvoice(1).description("rate")).isReplayed());
        // La primera vez se encoló y se cortó la conexión: el reintento recibe esa misma respuesta
        assertTrue(api.invoices().create(new CreateInvoice(1).description("drop")).isReplayed());
    }

    @Test
    void sinReintentosUnCorteAvisaConLaClaveUsada() {
        Facturear once = client("test_sk_mock").maxRetries(0).build();
        String key = "pedido-" + UUID.randomUUID();
        ConnectionException error = assertThrows(ConnectionException.class, () -> once.invoices().create(new CreateInvoice(1).description("drop"), key));
        assertEquals(key, error.getIdempotencyKey());
        assertNotNull(error.getCause());
    }

    @Test
    void unRechazoDeArcaTraeElMotivo() {
        InvoiceRejectedException error = assertThrows(InvoiceRejectedException.class, () -> issue(new CreateInvoice(1).description("reject")));
        assertTrue(error.getMessages().get(0).startsWith("10016"));
        assertTrue(error.getMessage().startsWith("10016"));
        assertEquals("error", error.getItem().getStatus());
    }

    @Test
    void elMotivoPuedeSerTextoOLista() {
        assertEquals(List.of("uno"), Facturear.errorMessagesOf(item(Map.of("errorMessages", "uno", "error", "otro"))));
        assertEquals(List.of("uno", "{\"code\":1}"), Facturear.errorMessagesOf(item(Map.of("errorMessages", List.of("uno", Map.of("code", 1))))));
        assertEquals(List.of("otro"), Facturear.errorMessagesOf(item(Map.of("error", "otro"))));
        assertEquals(List.of("otro"), Facturear.errorMessagesOf(item(Map.of("errorMessages", List.of(), "error", "otro"))));
        assertEquals(List.of(), Facturear.errorMessagesOf(new BatchItem(Map.of())));
    }

    static BatchItem item(Map<String, Object> responseBody) {
        return new BatchItem(Map.of("responseBody", responseBody));
    }

    @Test
    void siElLoteNoTerminaAvisaCualEs() {
        BatchTimeoutException error = assertThrows(BatchTimeoutException.class,
            () -> api.invoices().createAndWait(new CreateInvoice(1).description("stuck"), null, Duration.ofMillis(30), POLL));
        assertTrue(error.getBatchId().startsWith("bat_"));
    }

    @Test
    void losErroresDeLaApiTraenCodigoYQueHacer() {
        ApiException plan = assertThrows(ApiException.class, () -> api.invoices().create(new CreateInvoice(1).description("plan")));
        assertEquals(403, plan.getStatus());
        assertEquals("PLAN_REQUIRED", plan.getCode());
        assertEquals("https://www.facture.ar/app/planes", plan.getBody().get("upgradeUrl"));
        assertNotNull(plan.getResolution());
        ApiException invalid = assertThrows(ApiException.class, () -> api.invoices().create(new CreateInvoice(0)));
        assertEquals(400, invalid.getStatus());
        assertEquals(1, ((List<?>) invalid.getDetails()).size());
        ApiException unauthorized = assertThrows(ApiException.class, () -> client("mala").build().invoices().list());
        assertEquals(401, unauthorized.getStatus());
        assertEquals("unauthorized", unauthorized.getCode());
    }

    @Test
    void lotesCrearAgregarEsperarYReintentar() {
        Queued queued = api.invoices().createBatch(List.of(new CreateInvoice(10), new CreateInvoice(20).description("reject")));
        api.batches().add(queued.getBatchId(), List.of(new CreateInvoice(30)));
        Batch batch = api.batches().waitFor(queued.getBatchId(), WAIT, POLL);
        assertEquals("completed_with_errors", batch.getStatus());
        assertEquals(2, batch.getSuccessfulItems());
        assertEquals(1, batch.getFailedItems());
        BatchItem failed = batch.getItems().stream().filter(item -> item.getStatus().equals("error")).findFirst().orElseThrow();
        assertEquals("pending", api.batches().retryItem(batch.getId(), failed.getId()).getNewStatus());
        assertEquals("completed", api.batches().waitFor(batch.getId(), WAIT, POLL).getStatus());
        assertEquals(1, api.batches().list(null, 1).getBatches().size());
    }

    @Test
    void listarPdfXmlMailYAnular() {
        // El receptor es único para que otra corrida contra el mismo mock no cambie el resultado
        String receptor = "Ana Ñandú " + UUID.randomUUID();
        Invoice invoice = issue(new CreateInvoice(500).clientName(receptor));
        InvoicePage page = api.invoices().list(new ListInvoicesParams().receptor(receptor).limit(5).status("success"));
        assertEquals(invoice.getId(), page.getInvoices().get(0).getId());
        assertEquals(5, page.getPagination().getLimit());
        assertEquals("%PDF-", new String(api.invoices().pdf(invoice.getId()), 0, 5, StandardCharsets.US_ASCII));
        assertTrue(api.invoices().xml(invoice.getId()).contains("FECAESolicitarResponse"));
        assertEquals(List.of("ana@example.com"), api.invoices().email(invoice.getId(), List.of("ana@example.com")).getTo());
        assertEquals(InvoiceType.NOTA_CREDITO_C, api.invoices().voidAndWait(invoice.getId(), null, WAIT, POLL).getInvoiceType());
        ApiException error = assertThrows(ApiException.class, () -> api.invoices().voidInvoice(invoice.getId()));
        assertEquals(409, error.getStatus());
        assertNotNull(error.getBody().get("creditNoteId"));
    }

    @Test
    void mandaTodosLosCampos() {
        CreateInvoice full = new CreateInvoice(new BigDecimal("12100.10"))
            .cuit("20111111112").cuitId("c1").description("Venta").docTipo(DocType.CUIT).docNro(20123456789L).condicionIVAReceptorId(1)
            .clientName("Juan Pérez").clientAddress("Calle 1").condicionVenta("contado").emailTo(List.of("ana@example.com"))
            .invoiceType(InvoiceType.FACTURA_B).ptoVta(3).concepto(3).cbteFch("20261228").fchServDesde("20261201").fchServHasta("20261231").fchVtoPago("20270110")
            .monId("PES").monCotiz(1).export(new ExportData(212, 55000002126L, "1 Main St").kind(2).taxId("12-3").language(2).paymentDate("20270110")
                .paymentTerms("30 días").incoterms("FOB").incotermsDetail("Buenos Aires").permit("N").paidInSameCurrency(true).commercialNotes("Nada"))
            .impNeto(new BigDecimal("10000.10")).impIVA(2100).impTrib(0).impTotConc(0).impOpEx(0)
            .iva(List.of(new Iva(IvaRate.IVA_21, 10000, 2100))).tributos(List.of(new Tributo(7, "Percepción IIBB", 10000, 3, 300)))
            .opcionales(List.of(new Opcional("2101", "0000003100000000000001"))).compradores(List.of(new Comprador(80, 20123456789L, 100)))
            .periodoAsoc(new PeriodoAsoc("20261201", "20261231")).actividades(List.of(new Actividad(620100)))
            .items(List.of(new InvoiceLine("Clase").quantity(new BigDecimal("0.1")).unitPrice(100000).discount(0).ivaRate(21).subtotal(10000)))
            .cbtesAsoc(List.of(new CbteAsoc(6, 3, 12).cuit("20111111112").cbteFch("20261201")));
        // El mock rechaza cualquier campo que no conozca y devuelve lo que recibió
        Map<String, Object> sent = issue(full).getFeCAEReq();
        assertEquals(34, sent.size());
        assertEquals(20123456789L, sent.get("docNro"));
        assertEquals(new BigDecimal("12100.10").doubleValue(), ((BigDecimal) sent.get("impTotal")).doubleValue());
        assertEquals("{\"impTotal\":15000.10,\"impNeto\":15000}", new CreateInvoice(new BigDecimal("15000.10")).impNeto(new BigDecimal("1.5E4")).cuit(null).toString());
    }

    @Test
    void webhooksAdministrar() {
        String url = "https://example.com/facturear";
        List<String> events = List.of(WebhookEvent.INVOICE_COMPLETED);
        ApiException error = assertThrows(ApiException.class, () -> api.webhooks().create(url, events));
        assertEquals("TEST_KEY_READ_ONLY", error.getCode());
        Facturear production = client("prod_sk_mock").build();
        Webhook created = production.webhooks().create(url, events);
        assertEquals("whsec_mock", created.getSecret());
        assertFalse(production.webhooks().update(created.getId(), new WebhookUpdate().isActive(false)).isActive());
        assertTrue(production.webhooks().list().stream().anyMatch(item -> item.getId().equals(created.getId())));
        assertTrue(production.webhooks().delete(created.getId()));
    }

    @Test
    void webhooksVerificarLaFirma() {
        String body = "{\"id\":\"evt_1\",\"event\":\"invoice.completed\",\"nota\":\"ñ\"}";
        String v1 = "2f31fa4796029b784fe9935a545ef51042e48ecc01c8635cd97ccb195532bbfa";
        String signature = "t=1700000000,v1=" + v1;
        assertEquals("evt_1", verify(body, signature, "whsec_test", 1700000100).getId());
        assertEquals("ñ", verify(body, "t=1700000000,v1=00,v1=" + v1, "whsec_test", 1700000100).raw().get("nota"));
        assertRejected(body + " ", signature, "whsec_test", 1700000100);
        assertRejected(body, signature, "whsec_otro", 1700000100);
        assertRejected(body, signature, "", 1700000100);
        assertRejected(body, signature, "whsec_test", 1700000301);
        assertRejected(body, signature, "whsec_test", 1699999699);
        assertThrows(WebhookSignatureException.class, () -> Facturear.verifyWebhook(body, signature, "whsec_test"));
        assertEquals("evt_1", Facturear.verifyWebhook(body.getBytes(StandardCharsets.UTF_8), signature, "whsec_test", Duration.ZERO, Instant.now()).getId());
        for (String bad : new String[] {null, "", "t=1700000000", "v1=00", "t=x,v1=zz"}) assertRejected(body, bad, "whsec_test", 1700000100);
    }

    static WebhookPayload verify(String body, String signature, String secret, long now) {
        return Facturear.verifyWebhook(body.getBytes(StandardCharsets.UTF_8), signature, secret, Duration.ofSeconds(300), Instant.ofEpochSecond(now));
    }

    static void assertRejected(String body, String signature, String secret, long now) {
        assertThrows(WebhookSignatureException.class, () -> verify(body, signature, secret, now));
    }

    @Test
    void sinClaveOConClaveInvalidaAvisa() {
        assertTrue(assertThrows(FacturearException.class, () -> new Facturear("")).getMessage().contains("https://www.facture.ar/app/api-keys"));
        FacturearException error = assertThrows(FacturearException.class, () -> new Facturear("test_sk_\nmala"));
        assertFalse(error.getMessage().contains("mala"));
        assertThrows(FacturearException.class, () -> api.invoices().create(new CreateInvoice(1), ""));
        assertThrows(FacturearException.class, () -> api.invoices().create(new CreateInvoice(1), "x".repeat(256)));
        assertFalse(api.toString().contains("test_sk_mock"));
    }

    @Test
    void noSigueRedireccionesYToleraErroresSinJson() throws Exception {
        List<String> requests = new ArrayList<>();
        try (Server server = new Server((path, attempt) -> {
            requests.add(path);
            return new Answer(302, "<html>", "Location", "/otro");
        })) {
            ApiException error = assertThrows(ApiException.class, () -> server.client().invoices().get("a/b"));
            assertEquals(302, error.getStatus());
            assertEquals("http_302", error.getCode());
            assertEquals("HTTP 302", error.getMessage());
            assertEquals(List.of("/api/invoices/a%2Fb"), requests);
        }
    }

    @Test
    void unPostSinClaveNoSeReintenta() throws Exception {
        AtomicInteger calls = new AtomicInteger();
        try (Server server = new Server((path, attempt) -> {
            calls.incrementAndGet();
            return new Answer(503, "{}");
        })) {
            assertThrows(ApiException.class, () -> server.client().invoices().email("inv_1", List.of("ana@example.com")));
            assertEquals(1, calls.get());
        }
    }

    @Test
    void elTiempoMaximoIncluyeElCuerpo() throws Exception {
        try (Server server = new Server((path, attempt) -> new Answer(200, null))) {
            Facturear slow = Facturear.builder().apiKey("test_sk_mock").baseUrl(server.url).timeout(Duration.ofMillis(300)).maxRetries(0).build();
            assertTimeoutPreemptively(Duration.ofSeconds(5), () -> assertThrows(ConnectionException.class, () -> slow.invoices().get("inv_1")));
        }
    }

    @Test
    void siSeCortaLaEsperaElErrorTraeLaClaveDeLaFactura() throws Exception {
        try (Server server = new Server((path, attempt) -> path.contains("batches") ? new Answer(500, "no es JSON") : new Answer(200, "{\"batchId\":\"bat_1\"}"))) {
            Facturear once = Facturear.builder().apiKey("test_sk_mock").baseUrl(server.url).maxRetries(0).build();
            ApiException error = assertThrows(ApiException.class, () -> once.invoices().createAndWait(new CreateInvoice(1), "pedido-1"));
            assertEquals("http_500", error.getCode());
            assertEquals("pedido-1", error.getIdempotencyKey());
        }
        for (String description : List.of("reject", "stuck")) {
            String key = java.util.UUID.randomUUID().toString();
            FacturearException error = assertThrows(FacturearException.class,
                () -> api.invoices().createAndWait(new CreateInvoice(1).description(description), key, Duration.ofMillis(500), POLL));
            assertEquals(key, error.getIdempotencyKey());
        }
    }

    @Test
    void unaRespuestaQueNoEsJsonTraeLaClave() throws Exception {
        try (Server server = new Server((path, attempt) -> new Answer(200, "<html>"))) {
            ApiException error = assertThrows(ApiException.class, () -> server.client().invoices().create(new CreateInvoice(1), "pedido-1"));
            assertEquals(List.of("http_200", "pedido-1"), List.of(error.getCode(), error.getIdempotencyKey()));
        }
    }

    interface Handler {
        Answer answer(String path, int attempt);
    }

    static final class Answer {
        final int status;
        final String body;
        final String[] headers;

        /** Sin cuerpo, la respuesta queda a medias. */
        Answer(int status, String body, String... headers) {
            this.status = status;
            this.body = body;
            this.headers = headers;
        }
    }

    /** Un servidor para lo que el mock no cubre. */
    static final class Server implements AutoCloseable {
        final HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        final String url = "http://127.0.0.1:" + server.getAddress().getPort();
        final AtomicInteger attempts = new AtomicInteger();

        Server(Handler handler) throws java.io.IOException {
            server.createContext("/", exchange -> {
                Answer answer = handler.answer(exchange.getRequestURI().getRawPath(), attempts.incrementAndGet());
                for (int i = 0; i < answer.headers.length; i += 2) exchange.getResponseHeaders().add(answer.headers[i], answer.headers[i + 1]);
                byte[] body = answer.body == null ? "{".getBytes(StandardCharsets.UTF_8) : answer.body.getBytes(StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(answer.status, answer.body == null ? 100 : body.length);
                exchange.getResponseBody().write(body);
                exchange.getResponseBody().flush();
                if (answer.body != null) exchange.close();
            });
            server.start();
        }

        Facturear client() {
            return Facturear.builder().apiKey("test_sk_mock").baseUrl(url).build();
        }

        @Override
        public void close() {
            server.stop(0);
        }
    }
}
