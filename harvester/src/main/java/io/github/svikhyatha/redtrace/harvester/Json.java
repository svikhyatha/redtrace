package io.github.svikhyatha.redtrace.harvester;

import java.util.List;
import java.util.Map;
import tools.jackson.databind.json.JsonMapper;

/**
 * The only place that touches the JSON library. Parsed JSON is plain Java: Map, List, String, Number,
 * Boolean. Error messages never contain the JSON text.
 */
final class Json {

    private static final JsonMapper MAPPER = JsonMapper.builder().build();

    private Json() {
    }

    @SuppressWarnings("unchecked")
    static Map<String, Object> parseObject(String json, String what) {
        Object value;
        try {
            value = MAPPER.readValue(json, Object.class);
        } catch (RuntimeException e) {
            throw new IllegalStateException("Unparseable JSON in " + what);
        }
        if (!(value instanceof Map)) {
            throw new IllegalStateException("Expected a JSON object in " + what);
        }
        return (Map<String, Object>) value;
    }

    static String write(Object value) {
        try {
            return MAPPER.writeValueAsString(value);
        } catch (RuntimeException e) {
            throw new IllegalStateException("Cannot write JSON");
        }
    }

    @SuppressWarnings("unchecked")
    static Map<String, Object> object(Object value) {
        return value instanceof Map ? (Map<String, Object>) value : null;
    }

    @SuppressWarnings("unchecked")
    static List<Object> array(Object value, String what) {
        if (value instanceof List) {
            return (List<Object>) value;
        }
        throw new IllegalStateException("Expected a JSON array: " + what);
    }

    static long longOf(Object value, long fallback) {
        return value instanceof Number number ? number.longValue() : fallback;
    }

    static String string(Object value, String fallback) {
        return value instanceof String text ? text : fallback;
    }

    static boolean bool(Object value) {
        return value instanceof Boolean flag && flag;
    }

    static long requirePositiveLong(Map<String, Object> map, String field, String what) {
        long value = longOf(map.get(field), -1);
        if (value <= 0) {
            throw new IllegalStateException("Missing or invalid " + field + " in " + what);
        }
        return value;
    }
}