package ar.facture.sdk;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Cliente de la API de facture.ar. La clave define el entorno: {@code test_sk_} prueba, {@code prod_sk_}
 * emite de verdad. Se puede compartir entre hilos.
 */
public final class Facturear {
    public static final String VERSION = "0.1.1";
    private static final double MAX_WAIT_SECONDS = 60;

    private final String apiKey;
    private final String baseUrl;
    private final Duration timeout;
    private final int maxRetries;
    private final HttpClient http;
    private final Invoices invoices = new Invoices(this);
    private final Batches batches = new Batches(this);
    private final Webhooks webhooks = new Webhooks(this);

    /** Lee la clave de la variable de entorno FACTUREAR_API_KEY. */
    public Facturear() {
        this(builder());
    }

    public Facturear(String apiKey) {
        this(builder().apiKey(apiKey));
    }

    private Facturear(Builder options) {
        String key = options.apiKey != null ? options.apiKey : System.getenv("FACTUREAR_API_KEY");
        if (key == null || key.isBlank()) {
            throw new FacturearException("Falta la API key. Creala en https://www.facture.ar/app/api-keys y pasala en apiKey o en FACTUREAR_API_KEY.");
        }
        apiKey = key.strip();
        if (!isPrintableAscii(apiKey)) {
            throw new FacturearException("La API key tiene caracteres inválidos. Copiala de nuevo de https://www.facture.ar/app/api-keys.");
        }
        baseUrl = options.baseUrl.replaceAll("/+$", "");
        timeout = options.timeout;
        maxRetries = options.maxRetries;
        // Sin redirecciones: la clave no puede terminar en otro servidor
        http = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NEVER).connectTimeout(timeout).build();
    }

    public static Builder builder() {
        return new Builder();
    }

    public static final class Builder {
        private String apiKey;
        private String baseUrl = "https://www.facture.ar";
        private Duration timeout = Duration.ofSeconds(30);
        private int maxRetries = 3;

        private Builder() {}

        /** Por defecto, la variable de entorno FACTUREAR_API_KEY. */
        public Builder apiKey(String apiKey) {
            this.apiKey = apiKey;
            return this;
        }

        public Builder baseUrl(String baseUrl) {
            this.baseUrl = baseUrl;
            return this;
        }

        /** Tiempo máximo de cada pedido. Por defecto, 30 segundos. */
        public Builder timeout(Duration timeout) {
            this.timeout = timeout;
            return this;
        }

        /** Reintentos ante cortes, 5xx y 429. Por defecto, 3. */
        public Builder maxRetries(int maxRetries) {
            this.maxRetries = maxRetries;
            return this;
        }

        public Facturear build() {
            return new Facturear(this);
        }
    }

    public Invoices invoices() {
        return invoices;
    }

    public Batches batches() {
        return batches;
    }

    public Webhooks webhooks() {
        return webhooks;
    }

    /** El CAE y su vencimiento, o vacío si ARCA no la autorizó. */
    public static Optional<Cae> caeOf(Invoice invoice) {
        Object response = invoice.getFeCabResp() == null ? null : invoice.getFeCabResp().get("FeDetResp");
        Object detail = response instanceof Map ? ((Map<?, ?>) response).get("FECAEDetResponse") : null;
        if (detail instanceof List) detail = ((List<?>) detail).isEmpty() ? null : ((List<?>) detail).get(0);
        if (!(detail instanceof Map)) return Optional.empty();
        Object cae = ((Map<?, ?>) detail).get("CAE");
        Object expiresAt = ((Map<?, ?>) detail).get("CAEFchVto");
        if (cae == null || cae.toString().isEmpty()) return Optional.empty();
        return Optional.of(new Cae(cae.toString(), expiresAt == null ? "" : expiresAt.toString()));
    }

    /** Por qué falló un ítem de un lote. */
    public static List<String> errorMessagesOf(BatchItem item) {
        Map<String, Object> response = item.getResponseBody();
        if (response == null) return List.of();
        Object reason = response.get("errorMessages");
        if (reason == null || List.of().equals(reason)) reason = response.get("error");
        if (reason instanceof List) {
            List<String> messages = new ArrayList<>();
            for (Object entry : (List<?>) reason) messages.add(entry instanceof String ? (String) entry : Json.text(entry));
            return messages;
        }
        if (reason == null || reason.equals("")) return List.of();
        return List.of(reason instanceof String ? (String) reason : Json.text(reason));
    }

    /**
     * Verifica el header {@code Facturear-Signature} y devuelve el aviso. Acepta avisos de hasta 5 minutos.
     *
     * @param rawBody el cuerpo tal como llegó, antes de convertirlo de JSON
     * @throws WebhookSignatureException si la firma falta, no coincide o es vieja
     */
    public static WebhookPayload verifyWebhook(byte[] rawBody, String signature, String secret) {
        return verifyWebhook(rawBody, signature, secret, Duration.ofSeconds(300), Instant.now());
    }

    /** Igual que {@link #verifyWebhook(byte[], String, String)}, con el cuerpo como texto UTF-8. */
    public static WebhookPayload verifyWebhook(String rawBody, String signature, String secret) {
        return verifyWebhook(rawBody.getBytes(StandardCharsets.UTF_8), signature, secret);
    }

    /**
     * Igual que {@link #verifyWebhook(byte[], String, String)}, con otra tolerancia u otra hora.
     *
     * @param tolerance antigüedad máxima del aviso; {@link Duration#ZERO} la ignora
     * @param now la hora actual, para pruebas
     */
    public static WebhookPayload verifyWebhook(byte[] rawBody, String signature, String secret, Duration tolerance, Instant now) {
        return WebhookSignature.verify(rawBody, signature, secret, tolerance, now);
    }

    /**
     * Un pedido a la API, con reintentos. Sirve para operaciones que el SDK todavía no cubre.
     *
     * @param query parámetros de la URL; los nulos no se mandan
     * @param body se manda como JSON; null para no mandar cuerpo
     * @param idempotencyKey puede ser null: en ese caso un POST no se reintenta ante un corte o un 5xx
     */
    public HttpResponse<byte[]> request(String method, String path, Map<String, ?> query, Object body, String idempotencyKey, String accept) {
        if (idempotencyKey != null && (idempotencyKey.length() > 255 || !isPrintableAscii(idempotencyKey))) {
            throw new FacturearException("La clave de idempotencia tiene que tener entre 1 y 255 caracteres ASCII imprimibles");
        }
        URI uri = URI.create(baseUrl + path + queryString(query));
        HttpRequest.Builder builder = HttpRequest.newBuilder(uri)
            .timeout(timeout)
            .header("x-api-key", apiKey)
            .header("accept", accept)
            .header("user-agent", "facturear-java/" + VERSION);
        if (body != null) builder.header("content-type", "application/json");
        if (idempotencyKey != null) builder.header("idempotency-key", idempotencyKey);
        HttpRequest request = builder.method(method, body == null ? BodyPublishers.noBody() : BodyPublishers.ofByteArray(Json.write(body))).build();
        // Un POST sin clave podría repetir la operación: ese no se reintenta ante un corte o un 5xx
        boolean repeatable = !method.equals("POST") || idempotencyKey != null;

        for (int attempt = 0; ; attempt++) {
            boolean last = attempt >= maxRetries;
            HttpResponse<byte[]> response;
            try {
                response = send(request);
            } catch (IOException cause) {
                if (last || !repeatable) throw new ConnectionException("No hubo respuesta de " + uri.getAuthority(), idempotencyKey, cause);
                pause(backoff(attempt), idempotencyKey);
                continue;
            } catch (InterruptedException cause) {
                throw interrupted(idempotencyKey, cause);
            }
            int status = response.statusCode();
            if (status >= 200 && status < 300) return response;

            Map<String, Object> problem = parseProblem(response.body());
            String code = problem.get("code") == null ? "http_" + status : problem.get("code").toString();
            Double retryAfter = response.headers().firstValue("retry-after").map(Facturear::seconds).orElse(null);
            boolean retry = (status == 429 && retryAfter != null)
                || (status == 409 && code.equals("IDEMPOTENCY_KEY_IN_PROGRESS"))
                || (status >= 500 && repeatable);
            if (last || !retry) throw new ApiException(status, code, message(problem, status), problem, idempotencyKey);
            pause(retryAfter == null ? backoff(attempt) : Math.min(retryAfter, MAX_WAIT_SECONDS), idempotencyKey);
        }
    }

    /** HttpRequest.timeout solo cubre hasta los headers: acá el límite vale también para el cuerpo. */
    private HttpResponse<byte[]> send(HttpRequest request) throws IOException, InterruptedException {
        CompletableFuture<HttpResponse<byte[]>> future = http.sendAsync(request, BodyHandlers.ofByteArray());
        try {
            return future.get(timeout.toMillis(), TimeUnit.MILLISECONDS);
        } catch (ExecutionException e) {
            throw e.getCause() instanceof IOException ? (IOException) e.getCause() : new IOException(e.getCause());
        } catch (TimeoutException e) {
            future.cancel(true);
            throw new IOException("Se acabó el tiempo", e);
        } catch (InterruptedException e) {
            future.cancel(true);
            throw e;
        }
    }

    Map<String, Object> json(String method, String path, Map<String, ?> query, Object body) {
        return decode(request(method, path, query, body, null, "application/json"), null);
    }

    Map<String, Object> queue(String method, String path, Object body, String idempotencyKey) {
        String key = idempotencyKey == null ? UUID.randomUUID().toString() : idempotencyKey;
        HttpResponse<byte[]> response = request(method, path, null, body, key, "application/json");
        Map<String, Object> queued = decode(response, key);
        queued.put("idempotencyKey", key);
        queued.put("replayed", response.headers().firstValue("idempotent-replayed").filter("true"::equals).isPresent());
        return queued;
    }

    private static Map<String, Object> decode(HttpResponse<byte[]> response, String idempotencyKey) {
        try {
            return Json.object(response.body());
        } catch (IOException cause) {
            throw notJson(response, idempotencyKey, cause);
        }
    }

    static ApiException notJson(HttpResponse<byte[]> response, String idempotencyKey, IOException cause) {
        int status = response.statusCode();
        ApiException error = new ApiException(status, "http_" + status, "La respuesta de " + response.uri().getAuthority() + " no es el JSON esperado", Map.of(), idempotencyKey);
        error.initCause(cause);
        return error;
    }

    /** Un id dentro de la ruta. */
    static String segment(String id) {
        if (id == null || id.isBlank()) throw new IllegalArgumentException("Falta el id");
        return encode(id);
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20");
    }

    private static String queryString(Map<String, ?> query) {
        StringBuilder out = new StringBuilder();
        if (query != null) {
            query.forEach((name, value) -> {
                if (value != null) out.append(out.length() == 0 ? '?' : '&').append(encode(name)).append('=').append(encode(value.toString()));
            });
        }
        return out.toString();
    }

    private static boolean isPrintableAscii(String value) {
        return !value.isBlank() && value.chars().allMatch(c -> c >= 0x20 && c <= 0x7e);
    }

    private static Map<String, Object> parseProblem(byte[] data) {
        try {
            return Json.object(data);
        } catch (IOException e) {
            return Map.of();
        }
    }

    private static String message(Map<String, Object> problem, int status) {
        for (String field : List.of("detail", "message", "error")) {
            if (problem.get(field) != null) return problem.get(field).toString();
        }
        return "HTTP " + status;
    }

    private static Double seconds(String value) {
        try {
            double seconds = Double.parseDouble(value);
            return seconds >= 0 ? seconds : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static double backoff(int attempt) {
        return Math.min(0.5 * Math.pow(2, attempt), 8) * ThreadLocalRandom.current().nextDouble(0.75, 1.25);
    }

    private static void pause(double seconds, String idempotencyKey) {
        try {
            Thread.sleep(Math.round(seconds * 1000));
        } catch (InterruptedException cause) {
            throw interrupted(idempotencyKey, cause);
        }
    }

    private static ConnectionException interrupted(String idempotencyKey, InterruptedException cause) {
        Thread.currentThread().interrupt();
        return new ConnectionException("Se interrumpió el pedido", idempotencyKey, cause);
    }
}
