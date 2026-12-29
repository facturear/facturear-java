package ar.facture.sdk;

import java.util.List;
import java.util.Map;

public final class Webhook extends ApiObject {
    public Webhook(Map<String, Object> raw) {
        super(raw);
    }

    public String getId() {
        return string("id");
    }

    public String getUrl() {
        return string("url");
    }

    /** Ver {@link WebhookEvent}. */
    public List<String> getEvents() {
        return strings("events");
    }

    public Map<String, Object> getHeaders() {
        return object("headers");
    }

    public boolean isActive() {
        return bool("isActive");
    }

    /** El secreto de firma. Viene solo al crear el webhook. */
    public String getSecret() {
        return string("secret");
    }
}
