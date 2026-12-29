package ar.facture.sdk;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.StreamWriteFeature;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.json.JsonMapper;
import java.io.IOException;
import java.util.List;
import java.util.Map;

final class Json {
    private static final JsonMapper MAPPER = JsonMapper.builder()
        .enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS)
        .enable(StreamWriteFeature.WRITE_BIGDECIMAL_AS_PLAIN)
        .build();

    private Json() {}

    static byte[] write(Object value) {
        try {
            return MAPPER.writeValueAsBytes(value);
        } catch (JsonProcessingException e) {
            throw new FacturearException("No se pudo convertir el pedido a JSON", e);
        }
    }

    static String text(Object value) {
        try {
            return MAPPER.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            return String.valueOf(value);
        }
    }

    static Map<String, Object> object(byte[] data) throws IOException {
        Map<String, Object> value = MAPPER.readValue(data, new TypeReference<Map<String, Object>>() {});
        if (value == null) throw new IOException("Se esperaba un objeto JSON");
        return value;
    }

    static List<Map<String, Object>> list(byte[] data) throws IOException {
        List<Map<String, Object>> value = MAPPER.readValue(data, new TypeReference<List<Map<String, Object>>>() {});
        if (value == null) throw new IOException("Se esperaba una lista JSON");
        return value;
    }
}
