package ar.facture.sdk;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** La respuesta de {@link Facturear#request}, sin interpretar. */
public final class ApiResponse {
    private final int status;
    private final Map<String, List<String>> headers;
    private final byte[] body;

    ApiResponse(int status, Map<String, List<String>> headers, byte[] body) {
        Map<String, List<String>> sorted = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        sorted.putAll(headers);
        this.status = status;
        this.headers = Collections.unmodifiableMap(sorted);
        this.body = body;
    }

    public int getStatus() {
        return status;
    }

    /** Los headers, por nombre. No distingue mayúsculas de minúsculas. */
    public Map<String, List<String>> getHeaders() {
        return headers;
    }

    /** El primer valor de un header, o null si no vino. */
    public String getHeader(String name) {
        List<String> values = headers.get(name);
        return values == null ? null : values.get(0);
    }

    public byte[] getBody() {
        return body;
    }
}
