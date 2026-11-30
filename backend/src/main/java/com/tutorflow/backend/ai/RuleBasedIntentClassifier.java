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

    private static final Pattern COUNT_WITHDRAWN = Pattern.compile(
            "\\b(?:how many|count|number of)\\b.*\\bwithdrawn\\b",
            Pattern.CASE_INSENSITIVE);

    private static final Pattern LIST_WITHDRAWN = Pattern.compile(
            "\\b(?:show|list|view|display|see)\\b.*\\bwithdrawn\\b|\\bwithdrawn\\s+students?\\b",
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

    private static final Pattern ARCHIVE_BRANCH = Pattern.compile(
            "\\b(?:archive|deactivate|close)\\b",
            Pattern.CASE_INSENSITIVE);

    private static final Pattern RESTORE = Pattern.compile(
            "\\b(?:restore|reactivate|re-?enroll)\\b",
            Pattern.CASE_INSENSITIVE);

    private static final Pattern BRANCH_WORD = Pattern.compile(
            "\\bbranch(?:es)?\\b",
            Pattern.CASE_INSENSITIVE);

    private static final Pattern CREATE_BRANCH = Pattern.compile(
            "\\b(?:add|create|open|start|new)\\b.*\\bbranch\\b",
            Pattern.CASE_INSENSITIVE);

    private static final Pattern LIST_BRANCHES = Pattern.compile(
            "\\b(?:show|list|view|display|see)\\b.*\\bbranches\\b|\\bmy\\s+branches\\b|\\bbranch\\s+list\\b",
            Pattern.CASE_INSENSITIVE);

    private static final Pattern UPDATE_BRANCH_ADDRESS = Pattern.compile(
            "\\b(?:update|change|set)\\b.*\\b(?:address|location)\\b.*\\bbranch\\b|"
                    + "\\bbranch\\b.*\\b(?:address|location)\\b",
            Pattern.CASE_INSENSITIVE);

    private static final Pattern UPDATE_PHONE = Pattern.compile(
            "\\b(?:update|change|set|edit)\\b.*\\b(?:phone|contact|mobile)\\b|"
                    + "\\b(?:phone|contact|mobile)\\s+(?:number\\s+)?(?:update|change)\\b",
            Pattern.CASE_INSENSITIVE);

    private static final Pattern WITHDRAW_STUDENT = Pattern.compile(
            "\\b(?:withdraw|withdrawn|leaving|left|quitting|quit)\\b|"
                    + "\\bremove\\b.*\\b(?:student|enrollment|enrolment)\\b",
            Pattern.CASE_INSENSITIVE);

    private static final Pattern BULK_TRANSFER = Pattern.compile(
            "\\b(?:move|transfer|shift)\\b.*\\b(?:all|eligible|students)\\b.*\\bfrom\\b.*\\bto\\b",
            Pattern.CASE_INSENSITIVE);

    private static final Pattern TRANSFER = Pattern.compile(
            "\\b(?:move|transfer|shift)\\b",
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

        if (COUNT_WITHDRAWN.matcher(lower).find()) {
            return new IntentClassification(IntentType.COUNT_STUDENTS, Map.of("status", "WITHDRAWN"));
        }
        if (LIST_WITHDRAWN.matcher(lower).find() && !ARCHIVE_BRANCH.matcher(lower).find()) {
            return IntentClassification.of(IntentType.LIST_WITHDRAWN_STUDENTS);
        }

        if (ARCHIVE_BRANCH.matcher(lower).find()) {
            return new IntentClassification(IntentType.ARCHIVE_BRANCH,
                    Map.of("branchName", safe(parser.extractBranchMention(text))));
        }

        boolean mentionsBranch = BRANCH_WORD.matcher(lower).find();
        if (RESTORE.matcher(lower).find() && mentionsBranch) {
            return new IntentClassification(IntentType.RESTORE_BRANCH,
                    Map.of("branchName", safe(parser.extractBranchMention(text))));
        }
        if (RESTORE.matcher(lower).find()) {
            return new IntentClassification(IntentType.RESTORE_STUDENT, parser.extractRestoreFields(text));
        }

        if (UPDATE_BRANCH_ADDRESS.matcher(lower).find()) {
            return new IntentClassification(IntentType.UPDATE_BRANCH_ADDRESS,
                    parser.extractBranchAddressFields(text));
        }

        if (UPDATE_PHONE.matcher(lower).find() && !ADD_STUDENT.matcher(lower).find()) {
            return new IntentClassification(IntentType.UPDATE_STUDENT, parser.extractPhoneUpdateFields(text));
        }

        if (WITHDRAW_STUDENT.matcher(lower).find()) {
            return new IntentClassification(IntentType.WITHDRAW_STUDENT, parser.extractWithdrawFields(text));
        }

        if (BULK_TRANSFER.matcher(lower).find()) {
            return new IntentClassification(IntentType.TRANSFER_STUDENTS_BULK,
                    parser.extractBulkTransferFields(text));
        }
        if (TRANSFER.matcher(lower).find()) {
            return new IntentClassification(IntentType.TRANSFER_STUDENT, parser.extractTransferFields(text));
        }

        if (CREATE_BRANCH.matcher(lower).find()) {
            return new IntentClassification(IntentType.CREATE_BRANCH, parser.extractBranchCreationFields(text));
        }

        if (LIST_BRANCHES.matcher(lower).find()) {
            return IntentClassification.of(IntentType.LIST_BRANCHES);
        }

        if (COUNT_STUDENTS.matcher(lower).find()) {
            String branchName = parser.extractBranchMention(text);
            return new IntentClassification(IntentType.COUNT_STUDENTS,
                    branchName == null ? Map.of() : Map.of("branchName", branchName));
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

    private String safe(String value) {
        return value == null ? "" : value;
    }
}
