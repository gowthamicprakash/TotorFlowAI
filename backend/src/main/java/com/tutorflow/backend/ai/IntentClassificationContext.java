package com.tutorflow.backend.ai;

import java.util.Collections;
import java.util.Map;

/**
 * Context passed to the classifier so a clarification answer ("9876543210")
 * can be interpreted relative to the pending draft without guessing.
 */
public record IntentClassificationContext(String awaitingField, Map<String, Object> draft) {

    public IntentClassificationContext {
        draft = draft == null ? Collections.emptyMap() : Map.copyOf(draft);
    }

    public static IntentClassificationContext empty() {
        return new IntentClassificationContext(null, Collections.emptyMap());
    }
}
