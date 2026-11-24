package com.tutorflow.backend.ai;

public interface AiIntentClassifier {

    IntentClassification classify(String message, IntentClassificationContext context);
}
