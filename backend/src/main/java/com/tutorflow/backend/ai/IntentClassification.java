package com.tutorflow.backend.ai;

import java.util.Collections;
import java.util.Map;

public record IntentClassification(IntentType intent, Map<String, Object> fields) {

    public IntentClassification {
        fields = fields == null ? Collections.emptyMap() : Map.copyOf(fields);
    }

    public static IntentClassification of(IntentType intent) {
        return new IntentClassification(intent, Collections.emptyMap());
    }

    public String stringField(String key) {
        Object value = fields.get(key);
        return value == null ? null : value.toString();
    }

    public Long longField(String key) {
        Object value = fields.get(key);
        if (value == null) {
            return null;
        }
        try {
            return Long.valueOf(value.toString());
        } catch (NumberFormatException ex) {
            return null;
        }
    }
}
