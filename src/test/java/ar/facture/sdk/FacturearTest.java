package ar.facture.sdk;

import static java.util.Arrays.asList;
import static java.util.Collections.emptyList;
import static java.util.Collections.emptyMap;
import static java.util.Collections.singletonMap;
import static org.junit.jupiter.api.Assertions.*;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.math.BigDecimal;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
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
        assertEquals(new Cae("75123456789012", "20270110"), Facturear.caeOf(invoice).get());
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
        assertEquals(asList("uno"), Facturear.errorMessagesOf(item(map("errorMessages", "uno", "error", "otro"))));
        assertEquals(asList("uno", "{\"code\":1}"), Facturear.errorMessagesOf(item(singletonMap("errorMessages", asList("uno", singletonMap("code", 1))))));
        assertEquals(asList("otro"), Facturear.errorMessagesOf(item(singletonMap("error", "otro"))));
        assertEquals(asList("otro"), Facturear.errorMessagesOf(item(map("errorMessages", emptyList(), "error", "otro"))));
        assertEquals(emptyList(), Facturear.errorMessagesOf(new BatchItem(emptyMap())));
    }

    static Map<String, Object> map(String name, Object value, String otherName, Object otherValue) {
        Map<String, Object> map = new HashMap<>();
        map.put(name, value);
        map.put(otherName, otherValue);
        return map;
    }

    static BatchItem item(Map<String, Object> responseBody) {
        return new BatchItem(singletonMap("responseBody", responseBody));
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
        Queued queued = api.invoices().createBatch(asList(new CreateInvoice(10), new CreateInvoice(20).description("reject")));
        api.batches().add(queued.getBatchId(), asList(new CreateInvoice(30)));
        Batch batch = api.batches().waitFor(queued.getBatchId(), WAIT, POLL);
        assertEquals("completed_with_errors", batch.getStatus());
        assertEquals(2, batch.getSuccessfulItems());
        assertEquals(1, batch.getFailedItems());
        BatchItem failed = batch.getItems().stream().filter(item -> item.getStatus().equals("error")).findFirst().get();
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
        assertEquals(asList("ana@example.com"), api.invoices().email(invoice.getId(), asList("ana@example.com")).getTo());
        assertEquals(InvoiceType.NOTA_CREDITO_C, api.invoices().voidAndWait(invoice.getId(), null, WAIT, POLL).getInvoiceType());
        ApiException error = assertThrows(ApiException.class, () -> api.invoices().voidInvoice(invoice.getId()));
        assertEquals(409, error.getStatus());
        assertNotNull(error.getBody().get("creditNoteId"));
    }

    @Test
    void mandaTodosLosCampos() {
        CreateInvoice full = new CreateInvoice(new BigDecimal("12100.10"))
            .cuit("20111111112").cuitId("c1").description("Venta").docTipo(DocType.CUIT).docNro(20123456789L).condicionIVAReceptorId(1)
            .clientName("Juan Pérez").clientAddress("Calle 1").condicionVenta("contado").emailTo(asList("ana@example.com"))
            .invoiceType(InvoiceType.FACTURA_B).ptoVta(3).concepto(3).cbteFch("20261228").fchServDesde("20261201").fchServHasta("20261231").fchVtoPago("20270110")
            .monId("PES").monCotiz(1).export(new ExportData(212, 55000002126L, "1 Main St").kind(2).taxId("12-3").language(2).paymentDate("20270110")
                .paymentTerms("30 días").incoterms("FOB").incotermsDetail("Buenos Aires").permit("N").paidInSameCurrency(true).commercialNotes("Nada"))
            .impNeto(new BigDecimal("10000.10")).impIVA(2100).impTrib(0).impTotConc(0).impOpEx(0)
            .iva(asList(new Iva(IvaRate.IVA_21, 10000, 2100))).tributos(asList(new Tributo(7, "Percepción IIBB", 10000, 3, 300)))
            .opcionales(asList(new Opcional("2101", "0000003100000000000001"))).compradores(asList(new Comprador(80, 20123456789L, 100)))
            .periodoAsoc(new PeriodoAsoc("20261201", "20261231")).actividades(asList(new Actividad(620100)))
            .items(asList(new InvoiceLine("Clase").quantity(new BigDecimal("0.1")).unitPrice(100000).discount(0).ivaRate(21).subtotal(10000)))
            .cbtesAsoc(asList(new CbteAsoc(6, 3, 12).cuit("20111111112").cbteFch("20261201")));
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
        List<String> events = asList(WebhookEvent.INVOICE_COMPLETED);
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
        assertThrows(FacturearException.class, () -> api.invoices().create(new CreateInvoice(1), String.join("", Collections.nCopies(256, "x"))));
        assertFalse(api.toString().contains("test_sk_mock"));
    }

    @Test
    void noSigueRedireccionesYToleraErroresSinJson() throws Exception {
        try (Server server = new Server((exchange, attempt) -> send(exchange, 302, "<html>", "Location", "/otro"))) {
            ApiException error = assertThrows(ApiException.class, () -> server.client().invoices().get("a/b"));
            assertEquals(302, error.getStatus());
            assertEquals("http_302", error.getCode());
            assertEquals("HTTP 302", error.getMessage());
            assertEquals(asList("GET /api/invoices/a%2Fb null "), server.requests);
        }
    }

    @Test
    void unPostSinClaveNoSeReintenta() throws Exception {
        try (Server server = new Server((exchange, attempt) -> send(exchange, 503, "{}"))) {
            assertThrows(ApiException.class, () -> server.client().invoices().email("inv_1", asList("ana@example.com")));
            assertEquals(1, server.requests.size());
            // El método en minúsculas es el mismo POST
            assertThrows(ApiException.class, () -> server.client().request("post", "/api/otra", null, null, null, "application/json"));
            assertEquals(asList("POST /api/otra null "), server.requests.subList(1, server.requests.size()));
        }
    }

    @Test
    void elTiempoMaximoIncluyeElCuerpo() throws Exception {
        try (Server server = new Server((exchange, attempt) -> {
            exchange.sendResponseHeaders(200, 100);
            exchange.getResponseBody().write('{');
            exchange.getResponseBody().flush();
        })) {
            Facturear slow = Facturear.builder().apiKey("test_sk_mock").baseUrl(server.url).timeout(Duration.ofMillis(300)).maxRetries(0).build();
            assertTimeoutPreemptively(Duration.ofSeconds(5), () -> assertThrows(ConnectionException.class, () -> slow.invoices().get("inv_1")));
        }
    }

    @Test
    void siSeCortaLaEsperaElErrorTraeLaClaveDeLaFactura() throws Exception {
        try (Server server = new Server((exchange, attempt) -> {
            if (exchange.getRequestURI().getPath().contains("batches")) send(exchange, 500, "no es JSON");
            else send(exchange, 200, "{\"batchId\":\"bat_1\"}");
        })) {
            Facturear once = Facturear.builder().apiKey("test_sk_mock").baseUrl(server.url).maxRetries(0).build();
            ApiException error = assertThrows(ApiException.class, () -> once.invoices().createAndWait(new CreateInvoice(1), "pedido-1"));
            assertEquals("http_500", error.getCode());
            assertEquals("pedido-1", error.getIdempotencyKey());
        }
        for (String description : asList("reject", "stuck")) {
            String key = UUID.randomUUID().toString();
            FacturearException error = assertThrows(FacturearException.class,
                () -> api.invoices().createAndWait(new CreateInvoice(1).description(description), key, Duration.ofMillis(500), POLL));
            assertEquals(key, error.getIdempotencyKey());
        }
    }

    @Test
    void unaRespuestaQueNoEsJsonTraeLaClave() throws Exception {
        try (Server server = new Server((exchange, attempt) -> send(exchange, 200, "<html>"))) {
            ApiException error = assertThrows(ApiException.class, () -> server.client().invoices().create(new CreateInvoice(1), "pedido-1"));
            assertEquals(asList("http_200", "pedido-1"), asList(error.getCode(), error.getIdempotencyKey()));
        }
    }

    @Test
    void unPatchCortadoSeReintentaConLaMismaClaveYElMismoCuerpo() throws Exception {
        try (Server server = new Server((exchange, attempt) -> {
            if (attempt == 1) exchange.close();
            else if (attempt == 2) cut(exchange);
            else send(exchange, 200, "{\"batchId\":\"bat_1\"}");
        })) {
            assertEquals("bat_1", server.client().batches().add("bat_1", asList(new CreateInvoice(30).clientName("Ana Ñandú")), "pedido-1").getBatchId());
            assertEquals(Collections.nCopies(3, "PATCH /api/invoices/batches/bat_1 pedido-1 [{\"impTotal\":30,\"clientName\":\"Ana Ñandú\"}]"), server.requests);
        }
    }

    @Test
    void unaRespuestaCortadaPorLaMitadEsUnCorte() throws Exception {
        try (Server server = new Server((exchange, attempt) -> cut(exchange))) {
            ConnectionException error = assertThrows(ConnectionException.class, () -> server.once().invoices().create(new CreateInvoice(1), "pedido-1"));
            assertEquals("pedido-1", error.getIdempotencyKey());
            assertThrows(ConnectionException.class, () -> server.once().invoices().pdf("inv_1"));
            StringWriter trace = new StringWriter();
            error.printStackTrace(new PrintWriter(trace));
            assertFalse(trace.toString().contains("test_sk_mock"));
        }
    }

    @Test
    void nadieRepiteUnPostPorSuCuenta() throws Exception {
        List<Script> failures = asList(
            (exchange, attempt) -> exchange.close(),
            (exchange, attempt) -> cut(exchange),
            (exchange, attempt) -> send(exchange, 503, "{}", "Retry-After", "0"),
            (exchange, attempt) -> send(exchange, 408, "{}"));
        for (Script failure : failures) {
            // Sin clave, con reintentos: el SDK tampoco lo repite
            try (Server server = new Server(failure)) {
                assertThrows(FacturearException.class, () -> server.client().batches().retryItem("bat_1", "job_1"));
                assertEquals(1, server.requests.size());
            }
            // Con clave, sin reintentos
            try (Server server = new Server(failure)) {
                assertThrows(FacturearException.class, () -> server.once().invoices().voidInvoice("inv_1", "pedido-1"));
                assertEquals(asList("POST /api/invoices/inv_1/credit-note pedido-1 "), server.requests);
            }
            // Por una conexión que ya se usó
            try (Server server = new Server((exchange, attempt) -> {
                if (attempt == 1) send(exchange, 200, "{}");
                else failure.run(exchange, attempt);
            })) {
                Facturear client = server.client();
                client.invoices().email("inv_1", asList("ana@example.com"));
                assertThrows(FacturearException.class, () -> client.invoices().email("inv_1", asList("ana@example.com")));
                assertEquals(2, server.requests.size());
            }
        }
    }

    @Test
    void elTiempoMaximoCortaUnaRespuestaQueLlegaDeAPoco() throws Exception {
        AtomicBoolean closed = new AtomicBoolean();
        List<Script> slow = asList(
            (exchange, attempt) -> sleep(3000),
            (exchange, attempt) -> {
                exchange.sendResponseHeaders(200, 1000);
                try {
                    for (int i = 0; i < 100; i++) {
                        exchange.getResponseBody().write(' ');
                        exchange.getResponseBody().flush();
                        sleep(50);
                    }
                } catch (IOException e) {
                    closed.set(true);
                }
            });
        for (Script script : slow) {
            try (Server server = new Server(script)) {
                Facturear client = Facturear.builder().apiKey("test_sk_mock").baseUrl(server.url).timeout(Duration.ofMillis(400)).maxRetries(0).build();
                long start = System.nanoTime();
                ConnectionException error = assertThrows(ConnectionException.class, () -> client.invoices().create(new CreateInvoice(1), "pedido-1"));
                long millis = (System.nanoTime() - start) / 1_000_000;
                assertEquals("pedido-1", error.getIdempotencyKey());
                assertTrue(millis >= 390 && millis < 2000, millis + " ms");
                for (int i = 0; script == slow.get(1) && !closed.get() && i < 40; i++) sleep(50);
            }
        }
        assertTrue(closed.get(), "la conexión quedó abierta");
        assertThrows(IllegalArgumentException.class, () -> Facturear.builder().apiKey("test_sk_mock").timeout(Duration.ZERO).build());
    }

    @Test
    void unaRedireccionNoLlevaLaClaveAOtroServidor() throws Exception {
        try (Server other = new Server((exchange, attempt) -> send(exchange, 200, "{}"))) {
            for (int status : new int[] {301, 302, 303, 307, 308}) {
                try (Server server = new Server((exchange, attempt) -> send(exchange, status, "", "Location", other.url + "/robar"))) {
                    ApiException error = assertThrows(ApiException.class, () -> server.client().invoices().create(new CreateInvoice(1), "pedido-1"));
                    assertEquals("http_" + status, error.getCode());
                    assertThrows(ApiException.class, () -> server.client().invoices().get("inv_1"));
                    assertEquals(2, server.requests.size());
                }
            }
            assertEquals(emptyList(), other.requests);
        }
    }

    @Test
    void unErrorConCuerpoLlegaEntero() throws Exception {
        for (int status : new int[] {400, 401, 403, 404, 409, 422}) {
            try (Server server = new Server((exchange, attempt) -> send(exchange, status, "{\"code\":\"X\",\"detail\":\"No, Ñandú\"}", "WWW-Authenticate", "Basic realm=\"x\""))) {
                List<ApiException> errors = asList(
                    assertThrows(ApiException.class, () -> server.client().invoices().create(new CreateInvoice(1), "pedido-1")),
                    assertThrows(ApiException.class, () -> server.client().batches().add("bat_1", asList(new CreateInvoice(1)), "pedido-1")),
                    assertThrows(ApiException.class, () -> server.client().webhooks().delete("wh_1")));
                for (ApiException error : errors) {
                    assertEquals(status, error.getStatus());
                    assertEquals("X", error.getCode());
                    assertEquals("No, Ñandú", error.getMessage());
                }
                assertEquals(3, server.requests.size());
            }
        }
    }

    @Test
    void interrumpirElHiloCortaElPedido() throws Exception {
        try (Server server = new Server((exchange, attempt) -> sleep(3000))) {
            AtomicReference<Throwable> error = new AtomicReference<>();
            AtomicBoolean interrupted = new AtomicBoolean();
            Thread thread = new Thread(() -> {
                try {
                    server.client().invoices().create(new CreateInvoice(1), "pedido-1");
                } catch (FacturearException e) {
                    error.set(e);
                    interrupted.set(Thread.currentThread().isInterrupted());
                }
            });
            thread.start();
            while (server.requests.isEmpty()) sleep(10);
            thread.interrupt();
            thread.join(1000);
            assertInstanceOf(ConnectionException.class, error.get());
            assertEquals("pedido-1", ((ConnectionException) error.get()).getIdempotencyKey());
            assertTrue(interrupted.get());
            assertEquals(1, server.requests.size());
        }
    }

    @Test
    void requestDevuelveLaRespuestaSinInterpretar() throws Exception {
        try (Server server = new Server((exchange, attempt) -> send(exchange, 201, "ñ", "X-Prueba", "uno"))) {
            ApiResponse response = server.client().request("PUT", "/api/otra", singletonMap("q", "a b&ñ"), singletonMap("a", 1), null, "text/plain");
            assertEquals(asList("PUT /api/otra?q=a%20b%26%C3%B1 null {\"a\":1}"), server.requests);
            assertEquals(201, response.getStatus());
            assertEquals("uno", response.getHeader("x-prueba"));
            assertEquals(asList("uno"), response.getHeaders().get("X-PRUEBA"));
            assertNull(response.getHeader("x-otra"));
            assertEquals("ñ", new String(response.getBody(), StandardCharsets.UTF_8));
        }
    }

    /** Qué contesta el servidor en cada intento. */
    interface Script {
        void run(HttpExchange exchange, int attempt) throws IOException;
    }

    static void send(HttpExchange exchange, int status, String body, String... headers) throws IOException {
        for (int i = 0; i < headers.length; i += 2) exchange.getResponseHeaders().add(headers[i], headers[i + 1]);
        byte[] data = body.getBytes(StandardCharsets.UTF_8);
        exchange.sendResponseHeaders(status, data.length == 0 ? -1 : data.length);
        if (data.length > 0) exchange.getResponseBody().write(data);
        exchange.close();
    }

    /** Promete 100 bytes, manda 10 y corta. */
    static void cut(HttpExchange exchange) throws IOException {
        exchange.sendResponseHeaders(200, 100);
        exchange.getResponseBody().write("{\"id\":\"abc".getBytes(StandardCharsets.UTF_8));
        exchange.getResponseBody().flush();
        exchange.close();
    }

    static void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /** Un servidor para lo que el mock no cubre. */
    static final class Server implements AutoCloseable {
        final HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        final ExecutorService threads = Executors.newCachedThreadPool();
        final String url = "http://127.0.0.1:" + server.getAddress().getPort();
        /** Lo que llegó: método, URL, clave de idempotencia y cuerpo. */
        final List<String> requests = Collections.synchronizedList(new ArrayList<>());

        Server(Script script) throws IOException {
            server.createContext("/", exchange -> {
                ByteArrayOutputStream body = new ByteArrayOutputStream();
                InputStream in = exchange.getRequestBody();
                for (int b; (b = in.read()) >= 0; ) body.write(b);
                int attempt;
                synchronized (requests) {
                    requests.add(exchange.getRequestMethod() + " " + exchange.getRequestURI() + " " + exchange.getRequestHeaders().getFirst("idempotency-key") + " " + body.toString("UTF-8"));
                    attempt = requests.size();
                }
                script.run(exchange, attempt);
            });
            server.setExecutor(threads);
            server.start();
        }

        Facturear client() {
            return Facturear.builder().apiKey("test_sk_mock").baseUrl(url).build();
        }

        Facturear once() {
            return Facturear.builder().apiKey("test_sk_mock").baseUrl(url).maxRetries(0).build();
        }

        @Override
        public void close() {
            server.stop(0);
            threads.shutdownNow();
        }
    }
}
