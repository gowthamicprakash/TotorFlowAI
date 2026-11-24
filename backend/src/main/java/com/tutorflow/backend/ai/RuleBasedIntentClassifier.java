package com.tutorflow.backend.ai;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
@RequiredArgsConstructor
public class RuleBasedIntentClassifier implements AiIntentClassifier {

    private static final Pattern CONFIRM = Pattern.compile(
            "^(?:yes|yeah|yep|yup|confirm|confirmed|ok|okay|sure|do it|go ahead|proceed|please do|add (?:her|him|it|them))\\b",
            Pattern.CASE_INSENSITIVE);

    private static final Pattern CANCEL = Pattern.compile(
            "^(?:no|nope|nah|cancel|stop|don'?t|do not|not now|forget it|leave it)\\b",
            Pattern.CASE_INSENSITIVE);

    private static final Pattern GREETING = Pattern.compile(
            "^(?:hi|hello|hey|namaste|good (?:morning|afternoon|evening))\\b",
            Pattern.CASE_INSENSITIVE);

    private static final Pattern HELP = Pattern.compile(
            "\\b(?:help|what can you do|commands?|how do i)\\b",
            Pattern.CASE_INSENSITIVE);

    private static final Pattern COUNT_STUDENTS = Pattern.compile(
            "\\b(?:how many|count|number of)\\b.*\\bstudents?\\b|\\bstudents?\\s+count\\b",
            Pattern.CASE_INSENSITIVE);

    private static final Pattern ADD_STUDENT = Pattern.compile(
            "\\b(?:add|create|enroll|enrol|register|new)\\b.*\\bstudents?\\b",
            Pattern.CASE_INSENSITIVE);

    private static final Pattern LIST_STUDENTS = Pattern.compile(
            "\\b(?:show|list|view|display|see|what are)\\b.*\\b(?:my\\s+)?students?\\b|\\bmy\\s+students\\b|^students$",
            Pattern.CASE_INSENSITIVE);

    private static final Pattern FIND_WITH_VERB = Pattern.compile(
            "^(?:find|search(?:\\s+for)?|look\\s*up)\\s+(?:a\\s+|the\\s+|my\\s+)?(?:student\\s+)?(.+)$",
            Pattern.CASE_INSENSITIVE);

    private static final Pattern FIND_WITH_SHOW = Pattern.compile(
            "^(?:show|get|view|display)\\s+(?:me\\s+)?(?:the\\s+)?student\\s+(.+)$",
            Pattern.CASE_INSENSITIVE);

    private final StudentCommandParser parser;

    @Override
    public IntentClassification classify(String message, IntentClassificationContext context) {
        String text = parser.normalize(message);
        if (text.isBlank()) {
            return IntentClassification.of(IntentType.UNKNOWN);
        }
        String lower = text.toLowerCase(Locale.ROOT);

        if (CONFIRM.matcher(lower).find()) {
            return IntentClassification.of(IntentType.CONFIRM);
        }
        if (CANCEL.matcher(lower).find()) {
            return IntentClassification.of(IntentType.CANCEL);
        }
        if (GREETING.matcher(lower).find()) {
            return IntentClassification.of(IntentType.GREETING);
        }
        if (HELP.matcher(lower).find()) {
            return IntentClassification.of(IntentType.HELP);
        }
        if (COUNT_STUDENTS.matcher(lower).find()) {
            return IntentClassification.of(IntentType.COUNT_STUDENTS);
        }
        if (ADD_STUDENT.matcher(lower).find()) {
            return new IntentClassification(IntentType.ADD_STUDENT, parser.extractStudentFields(text));
        }
        if (LIST_STUDENTS.matcher(lower).find()) {
            return IntentClassification.of(IntentType.LIST_STUDENTS);
        }

        String query = extractFindQuery(text);
        if (query != null && !query.isBlank()) {
            return new IntentClassification(IntentType.FIND_STUDENT, Map.of("query", query));
        }

        return IntentClassification.of(IntentType.UNKNOWN);
    }

    private String extractFindQuery(String text) {
        Matcher withVerb = FIND_WITH_VERB.matcher(text);
        if (withVerb.matches()) {
            return cleanQuery(withVerb.group(1));
        }
        Matcher withShow = FIND_WITH_SHOW.matcher(text);
        if (withShow.matches()) {
            return cleanQuery(withShow.group(1));
        }
        return null;
    }

    private String cleanQuery(String value) {
        String query = parser.normalize(value);
        query = query.replaceAll("^[\"'`]+|[\"'`]+$", "");
        return query;
    }
}
