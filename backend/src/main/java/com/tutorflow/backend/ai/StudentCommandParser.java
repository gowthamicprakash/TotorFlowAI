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

    private static final Pattern LEAVING_WORD = Pattern.compile(
            "^(.+?)\\s+(?:is\\s+|has\\s+|was\\s+)?(?:leaving|left|quitting|quit|withdrawing)\\b",
            Pattern.CASE_INSENSITIVE);

    private static final Pattern LEADING_OPERATION = Pattern.compile(
            "(?i)^(?:please\\s+)?(?:withdraw|remove|restore|reactivate|re-?enroll|move|transfer|shift|update|change|find|search(?:\\s+for)?|look\\s*up|show|get|view|display)\\b");

    private static final Pattern TRANSFER_PAIR = Pattern.compile(
            "(?i)\\b(?:move|transfer|shift)\\s+(?:the\\s+|student\\s+)?(.+?)\\s+from\\s+(?:the\\s+|my\\s+|our\\s+)?(.+?)\\s+to\\s+(?:the\\s+|my\\s+|our\\s+)?(.+)$");

    private static final Pattern TRANSFER_TO = Pattern.compile(
            "(?i)\\b(?:move|transfer|shift)\\s+(?:the\\s+|student\\s+)?(.+?)\\s+to\\s+(?:the\\s+|my\\s+|our\\s+)?(.+)$");

    private static final Pattern BULK_TRANSFER_PAIR = Pattern.compile(
            "(?i)\\bfrom\\s+(?:the\\s+|my\\s+|our\\s+)?(.+?)\\s+to\\s+(?:the\\s+|my\\s+|our\\s+)?(.+)$");

    private static final Pattern ADDRESS_TO = Pattern.compile(
            "(?i)\\b(?:address|location)\\b.*?\\bto\\s+(.+)$");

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

    public Map<String, Object> extractWithdrawFields(String text) {
        Map<String, Object> fields = new LinkedHashMap<>();
        String name = extractStudentName(text);
        if (name != null) {
            fields.put("studentName", name);
        }
        return fields;
    }

    public Map<String, Object> extractRestoreFields(String text) {
        Map<String, Object> fields = new LinkedHashMap<>();
        String name = extractStudentName(text);
        if (name != null) {
            fields.put("studentName", name);
        }
        String branch = extractBranchMention(text);
        if (branch != null) {
            fields.put("branchName", branch);
        }
        return fields;
    }

    public String extractStudentName(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        String value = normalize(text);
        Matcher leaving = LEAVING_WORD.matcher(value);
        if (leaving.find()) {
            value = leaving.group(1);
        }
        value = LEADING_OPERATION.matcher(value).replaceFirst(" ");
        value = value.replaceAll("(?i)['\u2019]s\\b", " ");
        value = BARE_CONTACT.matcher(value).replaceAll(" ");
        value = value.replaceAll("(?i)\\b(?:to|phone|contact|mobile|number|student|students|academy|"
                + "enrollment|enrolment|record|profile|details|the|my|our|his|her|their|as|an|active)\\b", " ");
        String cleaned = cleanName(value);
        return cleaned.isBlank() ? null : cleaned;
    }

    public Map<String, Object> extractTransferFields(String text) {
        Map<String, Object> fields = new LinkedHashMap<>();
        if (text == null || text.isBlank()) {
            return fields;
        }
        String value = normalize(text);
        Matcher pair = TRANSFER_PAIR.matcher(value);
        if (pair.find()) {
            putIfPresent(fields, "studentName", cleanStudentName(pair.group(1)));
            putIfPresent(fields, "fromBranchName", cleanBranchName(pair.group(2)));
            putIfPresent(fields, "toBranchName", cleanBranchName(pair.group(3)));
            return fields;
        }
        Matcher toOnly = TRANSFER_TO.matcher(value);
        if (toOnly.find()) {
            putIfPresent(fields, "studentName", cleanStudentName(toOnly.group(1)));
            putIfPresent(fields, "toBranchName", cleanBranchName(toOnly.group(2)));
        }
        return fields;
    }

    public Map<String, Object> extractBulkTransferFields(String text) {
        Map<String, Object> fields = new LinkedHashMap<>();
        if (text == null || text.isBlank()) {
            return fields;
        }
        Matcher pair = BULK_TRANSFER_PAIR.matcher(normalize(text));
        if (pair.find()) {
            putIfPresent(fields, "fromBranchName", cleanBranchName(pair.group(1)));
            putIfPresent(fields, "toBranchName", cleanBranchName(pair.group(2)));
        }
        return fields;
    }

    public Map<String, Object> extractBranchCreationFields(String text) {
        Map<String, Object> fields = new LinkedHashMap<>();
        if (text == null || text.isBlank()) {
            return fields;
        }
        String value = normalize(text);

        Matcher named = Pattern.compile("(?i)\\b(?:named|called)\\s+(.+)$").matcher(value);
        if (named.find()) {
            String remainder = named.group(1).trim();
            String name = remainder;
            String city = null;
            int inIndex = remainder.toLowerCase().lastIndexOf(" in ");
            if (inIndex > 0) {
                name = remainder.substring(0, inIndex);
                city = remainder.substring(inIndex + 4);
            }
            putIfPresent(fields, "branchName", cleanBranchName(name));
            putIfPresent(fields, "city", cleanPlace(city));
            return fields;
        }

        Matcher inCity = Pattern.compile("(?i)\\bbranch\\s+(?:in|at)\\s+(.+)$").matcher(value);
        if (inCity.find()) {
            String city = cleanPlace(inCity.group(1));
            putIfPresent(fields, "city", city);
            putIfPresent(fields, "branchName", city);
            return fields;
        }

        Matcher trailing = Pattern.compile("(?i)\\b(?:add|create|open|start)\\s+(?:a\\s+)?(?:new\\s+)?branch\\s+(.+)$")
                .matcher(value);
        if (trailing.find()) {
            putIfPresent(fields, "branchName", cleanBranchName(trailing.group(1)));
        }
        return fields;
    }

    public String extractBranchMention(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        String value = normalize(text);
        String[] patterns = {
                "(?i)\\b(?:my|our)\\s+(.+?)\\s+branch\\b",
                "(?i)\\b(?:archive|deactivate|close|restore|reactivate)\\s+"
                        + "(?:the\\s+|my\\s+|our\\s+)?(.+?)\\s+branch\\b",
                "(?i)\\bin\\s+(.+?)\\s+branch\\b",
                "(?i)\\b(?:the|your)\\s+(.+?)\\s+branch\\b"
        };
        for (String regex : patterns) {
            Matcher matcher = Pattern.compile(regex).matcher(value);
            if (matcher.find()) {
                String cleaned = cleanBranchName(matcher.group(1));
                if (cleaned != null && !cleaned.isBlank()) {
                    return cleaned;
                }
            }
        }
        return null;
    }

    public Map<String, Object> extractBranchAddressFields(String text) {
        Map<String, Object> fields = new LinkedHashMap<>();
        if (text == null || text.isBlank()) {
            return fields;
        }
        String value = normalize(text);
        putIfPresent(fields, "branchName", extractBranchMention(value));

        Matcher address = ADDRESS_TO.matcher(value);
        if (address.find()) {
            String cleaned = normalize(address.group(1));
            putIfPresent(fields, "address", cleaned);
        }
        return fields;
    }

    public Map<String, Object> extractPhoneUpdateFields(String text) {
        Map<String, Object> fields = new LinkedHashMap<>();
        if (text == null || text.isBlank()) {
            return fields;
        }
        putIfPresent(fields, "studentName", extractStudentName(text));
        String contact = extractNewContact(text);
        if (contact != null) {
            fields.put("contactNumber", contact);
        }
        return fields;
    }

    public String extractNewContact(String text) {
        if (text == null) {
            return null;
        }
        String labelled = extractContact(text);
        if (labelled != null) {
            return labelled;
        }
        Matcher bare = BARE_CONTACT.matcher(text);
        if (bare.find() && isValidContact(bare.group(1))) {
            return normalizeContact(bare.group(1));
        }
        return null;
    }

    public String cleanBranchName(String value) {
        if (value == null) {
            return null;
        }
        String cleaned = normalize(value)
                .replaceAll("(?i)\\b(?:branch|the|my|our)\\b", " ")
                .replaceAll("\\s+", " ")
                .replaceAll("^[-.,;:]+|[-.,;:]+$", "")
                .trim();
        return cleaned.isBlank() ? null : cleaned;
    }

    private String cleanStudentName(String value) {
        if (value == null) {
            return null;
        }
        String cleaned = cleanName(normalize(value)
                .replaceAll("(?i)\\b(?:all|eligible|the|students?)\\b", " "));
        return cleaned.isBlank() ? null : cleaned;
    }

    private String cleanPlace(String value) {
        if (value == null) {
            return null;
        }
        String cleaned = normalize(value).replaceAll("[.!]+$", "").trim();
        return cleaned.isBlank() ? null : cleaned;
    }

    private void putIfPresent(Map<String, Object> fields, String key, String value) {
        if (value != null && !value.isBlank()) {
            fields.put(key, value);
        }
    }
}
