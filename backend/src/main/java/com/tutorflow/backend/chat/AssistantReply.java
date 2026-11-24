package com.tutorflow.backend.chat;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

public record AssistantReply(String content, ChatOutcome outcome, Map<String, Object> metadata) {

    public AssistantReply {
        content = content == null ? "" : content;
        outcome = outcome == null ? ChatOutcome.INFO : outcome;
        metadata = metadata == null
                ? Collections.emptyMap()
                : Collections.unmodifiableMap(new LinkedHashMap<>(metadata));
    }

    public static AssistantReply of(String content, ChatOutcome outcome) {
        return new AssistantReply(content, outcome, Collections.emptyMap());
    }
}
