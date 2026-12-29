package ar.facture.sdk;

import com.fasterxml.jackson.annotation.JsonValue;
import java.util.LinkedHashMap;
import java.util.Map;

/** Base de los pedidos: solo viajan los campos que se cargaron. */
abstract class RequestObject<T extends RequestObject<T>> {
    private final Map<String, Object> fields = new LinkedHashMap<>();

    @JsonValue
    Map<String, Object> fields() {
        return fields;
    }

    /** Carga un campo por su nombre en la API, para los que el SDK todavía no conoce. Con null lo saca. */
    @SuppressWarnings("unchecked")
    public T set(String name, Object value) {
        if (value == null) fields.remove(name);
        else fields.put(name, value);
        return (T) this;
    }

    @Override
    public String toString() {
        return Json.text(fields);
    }
}
