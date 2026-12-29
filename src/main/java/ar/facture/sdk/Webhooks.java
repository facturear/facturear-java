package ar.facture.sdk;

import java.io.IOException;
import java.net.http.HttpResponse;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** Avisos a tu servidor. Para comprobar los que llegan, usá {@link Facturear#verifyWebhook}. */
public final class Webhooks {
    private static final String PATH = "/api/webhooks";
    private final Facturear client;

    Webhooks(Facturear client) {
        this.client = client;
    }

    public List<Webhook> list() {
        HttpResponse<byte[]> response = client.request("GET", PATH, null, null, null, "application/json");
        try {
            return Json.list(response.body()).stream().map(Webhook::new).collect(Collectors.toList());
        } catch (IOException cause) {
            throw Facturear.notJson(response, null, cause);
        }
    }

    /**
     * Necesita una clave de producción. {@link Webhook#getSecret()} viene una sola vez: guardalo.
     *
     * @param events ver {@link WebhookEvent}
     */
    public Webhook create(String url, List<String> events) {
        return create(url, events, null);
    }

    /** @param headers headers que facture.ar suma a cada aviso; puede ser null */
    public Webhook create(String url, List<String> events, Map<String, String> headers) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("url", url);
        body.put("events", events);
        if (headers != null) body.put("headers", headers);
        return new Webhook(client.json("POST", PATH, null, body));
    }

    public Webhook update(String id, WebhookUpdate changes) {
        return new Webhook(client.json("PUT", PATH + "/" + Facturear.segment(id), null, changes));
    }

    public boolean delete(String id) {
        return Boolean.TRUE.equals(client.json("DELETE", PATH + "/" + Facturear.segment(id), null, null).get("success"));
    }
}
