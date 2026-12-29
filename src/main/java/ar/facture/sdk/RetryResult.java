package ar.facture.sdk;

import java.util.Map;

public final class RetryResult extends ApiObject {
    public RetryResult(Map<String, Object> raw) {
        super(raw);
    }

    public boolean isSuccess() {
        return bool("success");
    }

    public String getItemId() {
        return string("itemId");
    }

    public String getNewStatus() {
        return string("newStatus");
    }

    public Integer getManualRetryCount() {
        return integer("manualRetryCount");
    }
}
