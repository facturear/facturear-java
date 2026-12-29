package ar.facture.sdk;

import java.io.IOException;
import java.io.UnsupportedEncodingException;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import okhttp3.Request;

/**
 * Cliente de la API de facture.ar. La clave define el entorno: {@code test_sk_} prueba, {@code prod_sk_}
 * emite de verdad. Se puede compartir entre hilos.
 */
public final class Facturear {
    public static final String VERSION = "0.2.0";
    private static final double MAX_WAIT_SECONDS = 60;

    private final String apiKey;
    private final String baseUrl;
    private final Duration timeout;
    private final int maxRetries;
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
        if (key == null || key.trim().isEmpty()) {
            throw new FacturearException("Falta la API key. Creala en https://www.facture.ar/app/api-keys y pasala en apiKey o en FACTUREAR_API_KEY.");
        }
        apiKey = key.trim();
        if (!isPrintableAscii(apiKey)) {
            throw new FacturearException("La API key tiene caracteres inválidos. Copiala de nuevo de https://www.facture.ar/app/api-keys.");
        }
        baseUrl = options.baseUrl.replaceAll("/+$", "");
        timeout = options.timeout;
        maxRetries = options.maxRetries;
        if (timeout.isZero() || timeout.isNegative()) throw new IllegalArgumentException("timeout tiene que ser mayor a cero");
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
        if (response == null) return Collections.emptyList();
        Object reason = response.get("errorMessages");
        if (reason == null || Collections.emptyList().equals(reason)) reason = response.get("error");
        if (reason instanceof List) {
            List<String> messages = new ArrayList<>();
            for (Object entry : (List<?>) reason) messages.add(entry instanceof String ? (String) entry : Json.text(entry));
            return messages;
        }
        if (reason == null || reason.equals("")) return Collections.emptyList();
        return Collections.singletonList(reason instanceof String ? (String) reason : Json.text(reason));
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
    public ApiResponse request(String method, String path, Map<String, ?> query, Object body, String idempotencyKey, String accept) {
        method = method.toUpperCase(Locale.ROOT);
        if (idempotencyKey != null && (idempotencyKey.length() > 255 || !isPrintableAscii(idempotencyKey))) {
            throw new FacturearException("La clave de idempotencia tiene que tener entre 1 y 255 caracteres ASCII imprimibles");
        }
        URI uri = URI.create(baseUrl + path + queryString(query));
        Request.Builder builder = new Request.Builder()
            .url(uri.toString())
            .header("x-api-key", apiKey)
            .header("accept", accept)
            .header("user-agent", "facturear-java/" + VERSION);
        if (body != null) builder.header("content-type", "application/json");
        if (idempotencyKey != null) builder.header("idempotency-key", idempotencyKey);
        // GET y HEAD van sin cuerpo; los demás siempre llevan uno, aunque sea vacío
        boolean empty = body == null && (method.equals("GET") || method.equals("HEAD"));
        Request request = builder.method(method, empty ? null : new Transport.Body(body == null ? new byte[0] : Json.write(body))).build();
        // Un POST sin clave podría repetir la operación: ese no se reintenta ante un corte o un 5xx
        boolean repeatable = !method.equals("POST") || idempotencyKey != null;

        for (int attempt = 0; ; attempt++) {
            boolean last = attempt >= maxRetries;
            ApiResponse response;
            try {
                response = Transport.send(request, timeout);
            } catch (IOException cause) {
                if (last || !repeatable) throw new ConnectionException("No hubo respuesta de " + uri.getAuthority(), idempotencyKey, cause);
                pause(backoff(attempt), idempotencyKey);
                continue;
            } catch (InterruptedException cause) {
                throw interrupted(idempotencyKey, cause);
            }
            int status = response.getStatus();
            if (status >= 200 && status < 300) return response;

            Map<String, Object> problem = parseProblem(response.getBody());
            String code = problem.get("code") == null ? "http_" + status : problem.get("code").toString();
            Double retryAfter = seconds(response.getHeader("retry-after"));
            boolean retry = (status == 429 && retryAfter != null)
                || (status == 409 && code.equals("IDEMPOTENCY_KEY_IN_PROGRESS"))
                || (status >= 500 && repeatable);
            if (last || !retry) throw new ApiException(status, code, message(problem, status), problem, idempotencyKey);
            pause(retryAfter == null ? backoff(attempt) : Math.min(retryAfter, MAX_WAIT_SECONDS), idempotencyKey);
        }
    }

    Map<String, Object> json(String method, String path, Map<String, ?> query, Object body) {
        return decode(request(method, path, query, body, null, "application/json"), null);
    }

    Map<String, Object> queue(String method, String path, Object body, String idempotencyKey) {
        String key = idempotencyKey == null ? UUID.randomUUID().toString() : idempotencyKey;
        ApiResponse response = request(method, path, null, body, key, "application/json");
        Map<String, Object> queued = decode(response, key);
        queued.put("idempotencyKey", key);
        queued.put("replayed", "true".equals(response.getHeader("idempotent-replayed")));
        return queued;
    }

    private Map<String, Object> decode(ApiResponse response, String idempotencyKey) {
        try {
            return Json.object(response.getBody());
        } catch (IOException cause) {
            throw notJson(response, idempotencyKey, cause);
        }
    }

    ApiException notJson(ApiResponse response, String idempotencyKey, IOException cause) {
        int status = response.getStatus();
        ApiException error = new ApiException(status, "http_" + status, "La respuesta de " + URI.create(baseUrl).getAuthority() + " no es el JSON esperado", Collections.emptyMap(), idempotencyKey);
        error.initCause(cause);
        return error;
    }

    /** Un id dentro de la ruta. */
    static String segment(String id) {
        if (id == null || id.trim().isEmpty()) throw new IllegalArgumentException("Falta el id");
        return encode(id);
    }

    private static String encode(String value) {
        try {
            return URLEncoder.encode(value, "UTF-8").replace("+", "%20");
        } catch (UnsupportedEncodingException e) {
            throw new IllegalStateException(e);
        }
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
        return !value.trim().isEmpty() && value.chars().allMatch(c -> c >= 0x20 && c <= 0x7e);
    }

    private static Map<String, Object> parseProblem(byte[] data) {
        try {
            return Json.object(data);
        } catch (IOException e) {
            return Collections.emptyMap();
        }
    }

    private static String message(Map<String, Object> problem, int status) {
        for (String field : new String[] {"detail", "message", "error"}) {
            if (problem.get(field) != null) return problem.get(field).toString();
        }
        return "HTTP " + status;
    }

    private static Double seconds(String value) {
        if (value == null) return null;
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
