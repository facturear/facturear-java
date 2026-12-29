package ar.facture.sdk;

import java.util.Map;

/** Lo que llega a tu servidor. Los campos propios de cada evento están en {@link #raw()}. */
public final class WebhookPayload extends ApiObject {
    public WebhookPayload(Map<String, Object> raw) {
        super(raw);
    }

    /** El mismo en cada reintento: usalo para no procesar dos veces el mismo evento. */
    public String getId() {
        return string("id");
    }

    /** Ver {@link WebhookEvent}. */
    public String getEvent() {
        return string("event");
    }

    public String getEnvironment() {
        return string("environment");
    }

    public String getTimestamp() {
        return string("timestamp");
    }
}
