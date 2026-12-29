package ar.facture.sdk;

import java.util.List;
import java.util.Map;

/** Cambios a un webhook. Lo que no se carga queda como estaba. */
public final class WebhookUpdate extends RequestObject<WebhookUpdate> {
    public WebhookUpdate url(String url) {
        return set("url", url);
    }

    /** Ver {@link WebhookEvent}. */
    public WebhookUpdate events(List<String> events) {
        return set("events", events);
    }

    /** Con null borra los headers que tenía. */
    public WebhookUpdate headers(Map<String, String> headers) {
        fields().put("headers", headers);
        return this;
    }

    public WebhookUpdate isActive(boolean isActive) {
        return set("isActive", isActive);
    }
}
