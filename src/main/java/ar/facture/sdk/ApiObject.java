package ar.facture.sdk;

import com.fasterxml.jackson.annotation.JsonValue;
import java.io.Serializable;
import java.math.BigDecimal;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Una respuesta de la API. Los campos sin método propio están en {@link #raw()}. */
public abstract class ApiObject implements Serializable {
    private final Map<String, Object> raw;

    ApiObject(Map<String, Object> raw) {
        this.raw = Collections.unmodifiableMap(raw);
    }

    /** La respuesta completa, tal como vino. */
    @JsonValue
    public Map<String, Object> raw() {
        return raw;
    }

    String string(String name) {
        Object value = raw.get(name);
        return value == null ? null : value.toString();
    }

    Integer integer(String name) {
        Object value = raw.get(name);
        return value instanceof Number ? ((Number) value).intValue() : null;
    }

    BigDecimal decimal(String name) {
        Object value = raw.get(name);
        return value instanceof Number ? new BigDecimal(value.toString()) : null;
    }

    boolean bool(String name) {
        return Boolean.TRUE.equals(raw.get(name));
    }

    /** null si el campo no vino o no es un objeto. */
    @SuppressWarnings("unchecked")
    Map<String, Object> object(String name) {
        return raw.get(name) instanceof Map ? (Map<String, Object>) raw.get(name) : null;
    }

    List<String> strings(String name) {
        return raw.get(name) instanceof List ? ((List<?>) raw.get(name)).stream().map(String::valueOf).collect(Collectors.toList()) : Collections.emptyList();
    }

    @SuppressWarnings("unchecked")
    <T> List<T> objects(String name, Function<Map<String, Object>, T> type) {
        if (!(raw.get(name) instanceof List)) return Collections.emptyList();
        return ((List<Map<String, Object>>) raw.get(name)).stream().map(type).collect(Collectors.toList());
    }

    @Override
    public boolean equals(Object other) {
        return other != null && other.getClass() == getClass() && ((ApiObject) other).raw.equals(raw);
    }

    @Override
    public int hashCode() {
        return raw.hashCode();
    }

    @Override
    public String toString() {
        return getClass().getSimpleName() + Json.text(raw);
    }
}
