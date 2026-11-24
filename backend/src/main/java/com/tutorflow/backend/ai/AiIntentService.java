package com.tutorflow.backend.ai;

import com.tutorflow.backend.dto.ChatStatusDTO;
import com.tutorflow.backend.exception.AiUnavailableException;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class AiIntentService {

    private final RuleBasedIntentClassifier ruleBasedClassifier;
    private final OpenAiCompatibleIntentClassifier openAiClassifier;

    @Value("${tutorflow.ai.provider:rules}")
    private String provider;

    @Value("${tutorflow.ai.model:gpt-4o-mini}")
    private String model;

    public IntentClassification classify(String message, IntentClassificationContext context) {
        if (isOpenAiProvider()) {
            if (!openAiClassifier.hasApiKey()) {
                throw new AiUnavailableException(
                        "The AI provider is configured but no API key is set, so I cannot process that request.");
            }
            return openAiClassifier.classify(message, context);
        }
        return ruleBasedClassifier.classify(message, context);
    }

    public ChatStatusDTO status() {
        if (isOpenAiProvider()) {
            boolean available = openAiClassifier.hasApiKey();
            return ChatStatusDTO.builder()
                    .provider("openai")
                    .available(available)
                    .model(model)
                    .message(available
                            ? "Connected to the configured AI model."
                            : "AI provider is configured but no API key is set. Chat actions are unavailable.")
                    .build();
        }

        return ChatStatusDTO.builder()
                .provider("rules")
                .available(true)
                .model(null)
                .message("Using the built-in deterministic command parser. No external AI provider is configured.")
                .build();
    }

    private boolean isOpenAiProvider() {
        return "openai".equalsIgnoreCase(provider == null ? "" : provider.trim());
    }
}
