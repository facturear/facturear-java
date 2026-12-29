package ar.facture.sdk;

import java.util.List;
import java.util.Map;

public final class EmailResult extends ApiObject {
    public EmailResult(Map<String, Object> raw) {
        super(raw);
    }

    public boolean isSent() {
        return bool("sent");
    }

    public List<String> getTo() {
        return strings("to");
    }
}
