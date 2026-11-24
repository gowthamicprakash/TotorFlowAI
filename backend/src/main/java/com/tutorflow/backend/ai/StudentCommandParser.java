package com.tutorflow.backend.ai;

import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Deterministic extraction of student fields from a teacher's message.
 * It is used by the built-in classifier and to fill clarification answers.
 */
@Component
public class StudentCommandParser {

    private static final int MIN_CONTACT_DIGITS = 7;
    private static final int MAX_CONTACT_DIGITS = 15;

    private static final Pattern CONTACT = Pattern.compile(
            "(?:contact(?:\\s+number)?|phone(?:\\s+number)?|mobile(?:\\s+number)?|number)\\s*(?:is|:|=)?\\s*(\\+?\\d[\\d\\s-]{5,})",
            Pattern.CASE_INSENSITIVE);

    private static final Pattern BARE_CONTACT = Pattern.compile(
            "(?:^|\\s)(\\+?\\d[\\d\\s-]{5,}\\d)(?:\\s|$)");

    private static final Pattern PARENT = Pattern.compile(
            "(?:parent|guardian)(?:\\s+name)?\\s*(?:is|:)?\\s*([A-Za-z][A-Za-z .'-]*)",
            Pattern.CASE_INSENSITIVE);

    private static final Pattern BATCH_AFTER_PREPOSITION = Pattern.compile(
            "(?:to|into|in|for)\\s+(?:the\\s+)?([A-Za-z0-9][\\w &'.\\-]*?)\\s+(?:batch|class|group)\\b",
            Pattern.CASE_INSENSITIVE);

    private static final Pattern BATCH_BEFORE_NAME = Pattern.compile(
            "\\b(?:batch|class|group)\\s+([A-Za-z0-9][\\w &'.\\-]+)",
            Pattern.CASE_INSENSITIVE);

    private static final Pattern AGE_YEARS_OLD = Pattern.compile(
            "\\b(\\d{1,2})\\s*(?:years?|yrs?)\\s*old\\b",
            Pattern.CASE_INSENSITIVE);

    private static final Pattern AGE_LABELLED = Pattern.compile(
            "\\bage(?:d)?\\s*(?:is|:)?\\s*(\\d{1,2})\\b",
            Pattern.CASE_INSENSITIVE);

    private static final Pattern NAME_NOISE = Pattern.compile(
            "(?i)\\b(?:named|called|name|is|the|a|an|new|please|with|whose|to|in|into|for|batch|class|group|contact|phone|mobile|number|parent|guardian|age|aged|years?|yrs?|old|at|of)\\b");

    public String normalize(String value) {
        if (value == null) {
            return "";
        }
        return value
                .replace('\u00A0', ' ')
                .replaceAll("\\s+", " ")
                .replaceAll("[.,!?;:]+$", "")
                .trim();
    }

    public String extractContact(String text) {
        if (text == null) {
            return null;
        }
        Matcher matcher = CONTACT.matcher(text);
        if (matcher.find()) {
            return normalizeContact(matcher.group(1));
        }
        Matcher bare = BARE_CONTACT.matcher(text);
        if (bare.find() && isValidContact(bare.group(1))) {
            return normalizeContact(bare.group(1));
        }
        return null;
    }

    public String normalizeContact(String value) {
        if (value == null) {
            return null;
        }
        String digits = value.replaceAll("[^0-9+]", "");
        return digits.isBlank() ? null : digits;
    }

    public boolean isValidContact(String value) {
        String digits = value == null ? "" : value.replaceAll("[^0-9]", "");
        return digits.length() >= MIN_CONTACT_DIGITS && digits.length() <= MAX_CONTACT_DIGITS;
    }

    public boolean looksLikeContact(String text) {
        return isValidContact(text);
    }

    public Map<String, Object> extractStudentFields(String text) {
        Map<String, Object> fields = new LinkedHashMap<>();
        if (text == null || text.isBlank()) {
            return fields;
        }

        String rest = text.replaceFirst("(?i)^.*?\\bstudent\\b", " ");
        if (rest.equals(text)) {
            rest = text;
        }

        String contact = extractContact(rest);
        if (contact != null) {
            fields.put("contactNumber", contact);
        }

        Matcher parentMatcher = PARENT.matcher(rest);
        if (parentMatcher.find()) {
            String parent = normalize(parentMatcher.group(1));
            if (!parent.isBlank()) {
                fields.put("parentOrGuardianName", parent);
            }
        }

        String batchName = extractBatchName(rest);
        if (batchName != null && !batchName.isBlank()) {
            fields.put("batchName", batchName);
        }

        Integer age = extractAge(rest);
        if (age != null) {
            fields.put("age", age);
        }

        String namePart = rest;
        namePart = CONTACT.matcher(namePart).replaceAll(" ");
        namePart = BARE_CONTACT.matcher(namePart).replaceAll(" ");
        namePart = PARENT.matcher(namePart).replaceAll(" ");
        namePart = BATCH_AFTER_PREPOSITION.matcher(namePart).replaceAll(" ");
        namePart = BATCH_BEFORE_NAME.matcher(namePart).replaceAll(" ");
        namePart = AGE_YEARS_OLD.matcher(namePart).replaceAll(" ");
        namePart = AGE_LABELLED.matcher(namePart).replaceAll(" ");
        namePart = NAME_NOISE.matcher(namePart).replaceAll(" ");
        String name = normalize(namePart);
        if (!name.isBlank()) {
            fields.put("fullName", name);
        }

        return fields;
    }

    public String cleanName(String value) {
        String cleaned = normalize(value);
        cleaned = cleaned.replaceAll("(?i)^(?:her|his|their)\\s+", "");
        cleaned = cleaned.replaceAll("(?i)^(?:the\\s+)?student'?s?\\s+", "");
        cleaned = cleaned.replaceAll("(?i)^name\\s+(?:is\\s+)?", "");
        cleaned = cleaned.replaceAll("(?i)^(?:it'?s|it\\s+is|that'?s)\\s+", "");
        cleaned = cleaned.replaceAll("^[\"'`]+|[\"'`]+$", "");
        return normalize(cleaned);
    }

    private String extractBatchName(String text) {
        Matcher afterPreposition = BATCH_AFTER_PREPOSITION.matcher(text);
        if (afterPreposition.find()) {
            return cleanBatch(afterPreposition.group(1));
        }
        Matcher beforeName = BATCH_BEFORE_NAME.matcher(text);
        if (beforeName.find()) {
            return cleanBatch(beforeName.group(1));
        }
        return null;
    }

    private String cleanBatch(String value) {
        return normalize(value)
                .replaceAll("(?i)\\b(?:batch|class|group|the)\\b", " ")
                .replaceAll("\\s+", " ")
                .trim();
    }

    private Integer extractAge(String text) {
        Matcher yearsOld = AGE_YEARS_OLD.matcher(text);
        if (yearsOld.find()) {
            return Integer.valueOf(yearsOld.group(1));
        }
        Matcher labelled = AGE_LABELLED.matcher(text);
        if (labelled.find()) {
            return Integer.valueOf(labelled.group(1));
        }
        return null;
    }
}
