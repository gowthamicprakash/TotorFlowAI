package com.tutorflow.backend.chat;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tutorflow.backend.ai.AiIntentService;
import com.tutorflow.backend.ai.IntentClassification;
import com.tutorflow.backend.ai.IntentClassificationContext;
import com.tutorflow.backend.ai.IntentType;
import com.tutorflow.backend.ai.StudentCommandParser;
import com.tutorflow.backend.dto.StudentDTO;
import com.tutorflow.backend.entity.Batch;
import com.tutorflow.backend.entity.Branch;
import com.tutorflow.backend.entity.Conversation;
import com.tutorflow.backend.entity.PendingAction;
import com.tutorflow.backend.entity.PendingActionStatus;
import com.tutorflow.backend.entity.Teacher;
import com.tutorflow.backend.exception.BusinessRuleException;
import com.tutorflow.backend.exception.ResourceNotFoundException;
import com.tutorflow.backend.repository.BatchRepository;
import com.tutorflow.backend.repository.BranchRepository;
import com.tutorflow.backend.repository.PendingActionRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
@Slf4j
public class ChatOrchestrator {

    private static final List<PendingActionStatus> ACTIVE_STATUSES =
            List.of(PendingActionStatus.COLLECTING, PendingActionStatus.PENDING_CONFIRMATION);

    private static final String ACTION_ADD_STUDENT = "ADD_STUDENT";

    private final PendingActionRepository pendingActionRepository;
    private final BranchRepository branchRepository;
    private final BatchRepository batchRepository;
    private final AiIntentService intentService;
    private final StudentCommandParser parser;
    private final StudentToolbox studentToolbox;
    private final ObjectMapper objectMapper;

    @Value("${tutorflow.ai.pending-action-ttl-minutes:15}")
    private long pendingActionTtlMinutes;

    public AssistantReply handle(Conversation conversation, Teacher teacher, String message) {
        PendingAction active = findActiveAction(conversation, teacher);

        Map<String, Object> draft = active == null ? Map.of() : readPayload(active);
        IntentClassificationContext context = active == null
                ? IntentClassificationContext.empty()
                : new IntentClassificationContext(missingField(draft), draft);

        IntentClassification classification = intentService.classify(message, context);

        if (active != null) {
            if (active.getStatus() == PendingActionStatus.COLLECTING) {
                return handleCollecting(conversation, teacher, active, message, classification);
            }
            return handleConfirmation(teacher, active, classification);
        }

        return handleIntent(conversation, teacher, message, classification);
    }

    private PendingAction findActiveAction(Conversation conversation, Teacher teacher) {
        Optional<PendingAction> found = pendingActionRepository
                .findFirstByConversationIdAndTeacherIdAndStatusInOrderByIdDesc(
                        conversation.getId(), teacher.getId(), ACTIVE_STATUSES);
        if (found.isEmpty()) {
            return null;
        }
        PendingAction action = found.get();
        if (action.getExpiresAt() != null && action.getExpiresAt().isBefore(LocalDateTime.now())) {
            action.setStatus(PendingActionStatus.EXPIRED);
            pendingActionRepository.save(action);
            log.info("event=pending_action_expired actionId={} teacherId={}", action.getId(), teacher.getId());
            return null;
        }
        return action;
    }

    private AssistantReply handleIntent(Conversation conversation, Teacher teacher, String message,
                                        IntentClassification classification) {
        return switch (classification.intent()) {
            case ADD_STUDENT -> beginAddStudent(conversation, teacher, message, classification.fields());
            case LIST_STUDENTS -> listStudents(teacher);
            case FIND_STUDENT -> findStudent(teacher, message, classification);
            case COUNT_STUDENTS -> countStudents(teacher);
            case HELP -> AssistantReply.of(helpText(), ChatOutcome.INFO);
            case GREETING -> AssistantReply.of(
                    "Hi! I can add students, list your students, find one by name, or count them. What would you like to do?",
                    ChatOutcome.INFO);
            case CONFIRM -> AssistantReply.of(
                    "There is no pending action to confirm right now.", ChatOutcome.INFO);
            case CANCEL -> AssistantReply.of(
                    "There is nothing to cancel right now.", ChatOutcome.INFO);
            default -> AssistantReply.of(
                    "I didn't catch that. I can add a student, list your students, find a student, or count them. "
                            + "Attendance, fees, and schedules are available on the dashboard.",
                    ChatOutcome.INFO);
        };
    }

    private AssistantReply beginAddStudent(Conversation conversation, Teacher teacher, String message,
                                            Map<String, Object> fields) {
        Map<String, Object> draft = new LinkedHashMap<>();
        mergeFields(draft, fields);
        normalizeDraft(draft);
        applyMentionedBranch(draft, message, teacher);

        PendingAction action = PendingAction.builder()
                .teacher(teacher)
                .conversation(conversation)
                .actionType(ACTION_ADD_STUDENT)
                .status(PendingActionStatus.COLLECTING)
                .payloadJson(writePayload(draft))
                .expiresAt(nextExpiry())
                .build();
        pendingActionRepository.save(action);

        return evaluateAddStudent(action, teacher, null);
    }

    private AssistantReply handleCollecting(Conversation conversation, Teacher teacher, PendingAction action,
                                            String message, IntentClassification classification) {
        if (classification.intent() == IntentType.CANCEL) {
            action.setStatus(PendingActionStatus.CANCELLED);
            pendingActionRepository.save(action);
            return cancelledReply(action);
        }

        if (classification.intent() == IntentType.ADD_STUDENT) {
            Map<String, Object> draft = readPayload(action);
            mergeFields(draft, classification.fields());
            normalizeDraft(draft);
            applyMentionedBranch(draft, message, teacher);
            action.setPayloadJson(writePayload(draft));
            pendingActionRepository.save(action);
            return evaluateAddStudent(action, teacher, null);
        }

        if (isTaskSwitch(classification.intent())) {
            action.setStatus(PendingActionStatus.CANCELLED);
            pendingActionRepository.save(action);
            AssistantReply reply = handleIntent(conversation, teacher, message, classification);
            return new AssistantReply("I cancelled the student you were adding. " + reply.content(),
                    reply.outcome(), reply.metadata());
        }

        if (classification.intent() == IntentType.CONFIRM) {
            return evaluateAddStudent(action, teacher, null);
        }

        Map<String, Object> draft = readPayload(action);
        String missing = missingField(draft);
        if ("fullName".equals(missing)) {
            String name = parser.cleanName(message);
            if (name.isBlank()) {
                return askForDetail(action, draft, "Who should I add to your student registry?");
            }
            draft.put("fullName", name);
            applyMentionedBranch(draft, message, teacher);
            action.setPayloadJson(writePayload(draft));
            pendingActionRepository.save(action);
            return evaluateAddStudent(action, teacher, null);
        }

        if ("contactNumber".equals(missing)) {
            String contact = parser.normalizeContact(message);
            if (!parser.isValidContact(contact)) {
                return askForDetail(action, draft,
                        "That contact number looks incomplete. Please share the full phone number.");
            }
            draft.put("contactNumber", contact);
            action.setPayloadJson(writePayload(draft));
            pendingActionRepository.save(action);
            return evaluateAddStudent(action, teacher, null);
        }

        if ("branchId".equals(missing)) {
            List<Branch> branches = branchRepository.findByTeacherId(teacher.getId());
            Branch matched = matchBranch(branches, message);
            if (matched == null) {
                String name = clean(draft.get("fullName"));
                return askForDetail(action, draft, "Which branch should I add " + safeName(name)
                        + " to? You have: " + joinBranchNames(branches) + ".");
            }
            draft.put("branchId", matched.getId());
            action.setPayloadJson(writePayload(draft));
            pendingActionRepository.save(action);
            return evaluateAddStudent(action, teacher, null);
        }

        return evaluateAddStudent(action, teacher, null);
    }

    private AssistantReply handleConfirmation(Teacher teacher, PendingAction action,
                                              IntentClassification classification) {
        Map<String, Object> meta = meta(ACTION_ADD_STUDENT, action.getId(), PendingActionStatus.PENDING_CONFIRMATION);

        if (classification.intent() == IntentType.CANCEL) {
            action.setStatus(PendingActionStatus.CANCELLED);
            pendingActionRepository.save(action);
            meta.put("status", PendingActionStatus.CANCELLED.name());
            return new AssistantReply("Cancelled — nothing was changed.", ChatOutcome.CANCELLED, meta);
        }

        if (classification.intent() != IntentType.CONFIRM) {
            String summary = action.getSummary() == null ? "I have a pending student to add." : action.getSummary();
            return new AssistantReply("Just to confirm: " + summary
                    + " Please reply yes to save or no to cancel.", ChatOutcome.CONFIRMATION, meta);
        }

        return executeAddStudent(teacher, action);
    }

    private AssistantReply executeAddStudent(Teacher teacher, PendingAction action) {
        if (!ACTION_ADD_STUDENT.equals(action.getActionType())) {
            action.setStatus(PendingActionStatus.FAILED);
            pendingActionRepository.save(action);
            return new AssistantReply("I can't execute that action.", ChatOutcome.FAILED,
                    meta(action.getActionType(), action.getId(), PendingActionStatus.FAILED));
        }

        Map<String, Object> payload = readPayload(action);
        try {
            StudentDTO created = studentToolbox.addStudent(teacher, payload);

            action.setStatus(PendingActionStatus.COMPLETED);
            action.setSummary(created.getFullName() + " added successfully");
            pendingActionRepository.save(action);

            Map<String, Object> meta = meta(ACTION_ADD_STUDENT, action.getId(), PendingActionStatus.COMPLETED);
            meta.put("student", created);
            log.info("event=ai_action_completed actionId={} teacherId={} studentId={}",
                    action.getId(), teacher.getId(), created.getId());

            return new AssistantReply(created.getFullName()
                    + " has been added successfully. The student list on your dashboard now includes "
                    + created.getFullName() + ".", ChatOutcome.COMPLETED, meta);
        } catch (BusinessRuleException | ResourceNotFoundException ex) {
            action.setStatus(PendingActionStatus.FAILED);
            pendingActionRepository.save(action);
            Map<String, Object> meta = meta(ACTION_ADD_STUDENT, action.getId(), PendingActionStatus.FAILED);
            meta.put("error", ex.getMessage());
            log.warn("event=ai_action_failed actionId={} teacherId={} reason={}",
                    action.getId(), teacher.getId(), ex.getMessage());
            return new AssistantReply("I couldn't add the student: " + ex.getMessage()
                    + " Nothing was saved.", ChatOutcome.FAILED, meta);
        } catch (Exception ex) {
            action.setStatus(PendingActionStatus.FAILED);
            pendingActionRepository.save(action);
            log.error("event=ai_action_failed actionId={} teacherId={}", action.getId(), teacher.getId(), ex);
            return new AssistantReply("I couldn't add the student because of an unexpected error. "
                    + "Nothing was saved. Please try again.", ChatOutcome.FAILED,
                    meta(ACTION_ADD_STUDENT, action.getId(), PendingActionStatus.FAILED));
        }
    }

    private AssistantReply evaluateAddStudent(PendingAction action, Teacher teacher, String preface) {
        Map<String, Object> draft = readPayload(action);
        normalizeDraft(draft);
        List<Branch> branches = branchRepository.findByTeacherId(teacher.getId());
        List<String> notes = new ArrayList<>();

        Long branchId = asLong(draft.get("branchId"));
        final Long initialBranchId = branchId;
        if (branchId != null && branches.stream().noneMatch(branch -> branch.getId().equals(initialBranchId))) {
            draft.remove("branchId");
            branchId = null;
        }

        if (branchId == null) {
            String branchName = clean(draft.get("branchName"));
            if (branchName != null) {
                Branch matched = matchBranch(branches, branchName);
                if (matched != null) {
                    branchId = matched.getId();
                    draft.put("branchId", branchId);
                    draft.remove("branchName");
                } else {
                    notes.add("I couldn't find a branch called \"" + branchName + "\".");
                    draft.remove("branchName");
                }
            }
            if (branchId == null && branches.size() == 1) {
                branchId = branches.get(0).getId();
                draft.put("branchId", branchId);
            }
        }

        String fullName = clean(draft.get("fullName"));
        if (fullName == null) {
            return askForDetail(action, draft, "Who should I add to your student registry?");
        }

        String contact = parser.normalizeContact(clean(draft.get("contactNumber")));
        if (contact == null) {
            return askForDetail(action, draft, "What is " + fullName + "'s contact number?");
        }
        if (!parser.isValidContact(contact)) {
            draft.remove("contactNumber");
            return askForDetail(action, draft,
                    "That contact number looks incomplete. What is " + fullName + "'s full phone number?");
        }
        draft.put("contactNumber", contact);

        if (branches.isEmpty()) {
            action.setStatus(PendingActionStatus.FAILED);
            pendingActionRepository.save(action);
            return new AssistantReply("You need at least one branch before I can add a student. "
                    + "Create a branch from the dashboard, then try again.", ChatOutcome.FAILED,
                    meta(ACTION_ADD_STUDENT, action.getId(), PendingActionStatus.FAILED));
        }

        if (branchId == null) {
            return askForDetail(action, draft, "Which branch should I add " + fullName + " to? You have: "
                    + joinBranchNames(branches) + ".");
        }

        String batchName = clean(draft.get("batchName"));
        if (batchName != null) {
            List<Batch> batches = batchRepository.findByBranchIdAndTeacherId(branchId, teacher.getId());
            Batch matchedBatch = matchBatch(batches, batchName);
            if (matchedBatch != null) {
                draft.put("batchId", matchedBatch.getId());
                draft.remove("batchName");
            } else {
                draft.remove("batchName");
                draft.remove("batchId");
                notes.add("I couldn't find a batch called \"" + batchName
                        + "\", so the student will be added without a batch.");
            }
        }

        Long batchId = asLong(draft.get("batchId"));
        if (batchId != null) {
            Long resolvedBranchId = branchId;
            final Long resolvedBatchId = batchId;
            boolean owned = batchRepository.findByBranchIdAndTeacherId(resolvedBranchId, teacher.getId())
                    .stream().anyMatch(batch -> batch.getId().equals(resolvedBatchId));
            if (!owned) {
                draft.remove("batchId");
                batchId = null;
            }
        }

        String parent = clean(draft.get("parentOrGuardianName"));
        Integer age = asInteger(draft.get("age"));
        final Long summaryBranchId = branchId;
        String branchName = branches.stream()
                .filter(branch -> branch.getId().equals(summaryBranchId))
                .map(Branch::getName)
                .findFirst()
                .orElse("your branch");
        String batchDisplay = null;
        if (batchId != null) {
            Long resolvedBatchId = batchId;
            batchDisplay = batchRepository.findByBranchIdAndTeacherId(branchId, teacher.getId()).stream()
                    .filter(batch -> batch.getId().equals(resolvedBatchId))
                    .map(Batch::getName)
                    .findFirst()
                    .orElse(null);
        }

        boolean duplicate = !studentToolbox.findDuplicates(teacher, fullName, contact).isEmpty();

        StringBuilder summary = new StringBuilder();
        if (preface != null && !preface.isBlank()) {
            summary.append(preface).append(' ');
        }
        summary.append("I have the details: ").append(fullName).append(", contact ").append(contact);
        if (parent != null) {
            summary.append(", parent/guardian ").append(parent);
        }
        if (age != null) {
            summary.append(", age ").append(age);
        }
        summary.append(", branch ").append(branchName);
        if (batchDisplay != null) {
            summary.append(", batch ").append(batchDisplay);
        }
        summary.append('.');
        if (!notes.isEmpty()) {
            summary.append(' ').append(String.join(" ", notes));
        }
        summary.append(duplicate
                ? " A student with this name and contact number already exists in your workspace."
                        + " Would you like me to add another record?"
                : " Would you like me to add this student?");

        action.setStatus(PendingActionStatus.PENDING_CONFIRMATION);
        action.setSummary(truncate(summary.toString(), 900));
        action.setPayloadJson(writePayload(draft));
        action.setExpiresAt(nextExpiry());
        pendingActionRepository.save(action);

        Map<String, Object> meta = meta(ACTION_ADD_STUDENT, action.getId(), PendingActionStatus.PENDING_CONFIRMATION);
        meta.put("summary", action.getSummary());
        return new AssistantReply(summary.toString(), ChatOutcome.CONFIRMATION, meta);
    }

    private AssistantReply askForDetail(PendingAction action, Map<String, Object> draft, String question) {
        action.setStatus(PendingActionStatus.COLLECTING);
        action.setSummary(null);
        action.setPayloadJson(writePayload(draft));
        action.setExpiresAt(nextExpiry());
        pendingActionRepository.save(action);

        return new AssistantReply(question, ChatOutcome.CLARIFICATION,
                meta(ACTION_ADD_STUDENT, action.getId(), PendingActionStatus.COLLECTING));
    }

    private AssistantReply cancelledReply(PendingAction action) {
        Map<String, Object> meta = meta(action.getActionType(), action.getId(), PendingActionStatus.CANCELLED);
        return new AssistantReply("Cancelled — nothing was changed.", ChatOutcome.CANCELLED, meta);
    }

    private AssistantReply listStudents(Teacher teacher) {
        List<StudentDTO> students = studentToolbox.listStudents(teacher);
        if (students.isEmpty()) {
            return AssistantReply.of("You don't have any students yet. Try: \"Add a student named Ananya "
                    + "with contact number 9876543210\".", ChatOutcome.INFO);
        }

        String names = students.stream()
                .limit(10)
                .map(StudentDTO::getFullName)
                .collect(Collectors.joining(", "));
        if (students.size() > 10) {
            names += " and " + (students.size() - 10) + " more";
        }

        Map<String, Object> meta = new LinkedHashMap<>();
        meta.put("intent", "LIST_STUDENTS");
        meta.put("count", students.size());
        meta.put("students", students.stream().limit(20).toList());

        return new AssistantReply("You have " + students.size()
                + (students.size() == 1 ? " student: " : " students: ") + names + ".",
                ChatOutcome.INFO, meta);
    }

    private AssistantReply findStudent(Teacher teacher, String message, IntentClassification classification) {
        String query = classification.stringField("query");
        if (query == null) {
            query = classification.stringField("fullName");
        }
        if (query == null) {
            query = stripFindPrefix(message);
        }
        if (query == null || query.isBlank()) {
            return AssistantReply.of("Which student would you like to find?", ChatOutcome.CLARIFICATION);
        }

        List<StudentDTO> matches = studentToolbox.findStudents(teacher, query);
        Map<String, Object> meta = new LinkedHashMap<>();
        meta.put("intent", "FIND_STUDENT");
        meta.put("query", query);
        meta.put("students", matches);

        if (matches.isEmpty()) {
            return new AssistantReply("I couldn't find a student matching \"" + query + "\".",
                    ChatOutcome.INFO, meta);
        }
        if (matches.size() == 1) {
            StudentDTO student = matches.get(0);
            return new AssistantReply("I found " + student.getFullName() + ", contact "
                    + student.getContactNumber() + ", branch " + student.getBranchName() + ".",
                    ChatOutcome.INFO, meta);
        }

        String names = matches.stream().map(StudentDTO::getFullName).collect(Collectors.joining(", "));
        return new AssistantReply("I found " + matches.size() + " students matching \"" + query + "\": "
                + names + ". Which one did you mean?", ChatOutcome.CLARIFICATION, meta);
    }

    private AssistantReply countStudents(Teacher teacher) {
        long count = studentToolbox.countStudents(teacher);
        Map<String, Object> meta = new LinkedHashMap<>();
        meta.put("intent", "COUNT_STUDENTS");
        meta.put("count", count);
        if (count == 0) {
            return new AssistantReply("You don't have any students yet.", ChatOutcome.INFO, meta);
        }
        return new AssistantReply("You have " + count + (count == 1 ? " student." : " students."),
                ChatOutcome.INFO, meta);
    }

    private boolean isTaskSwitch(IntentType intent) {
        return intent == IntentType.LIST_STUDENTS
                || intent == IntentType.FIND_STUDENT
                || intent == IntentType.COUNT_STUDENTS
                || intent == IntentType.HELP
                || intent == IntentType.GREETING;
    }

    private String missingField(Map<String, Object> draft) {
        if (clean(draft.get("fullName")) == null) {
            return "fullName";
        }
        String contact = parser.normalizeContact(clean(draft.get("contactNumber")));
        if (!parser.isValidContact(contact)) {
            return "contactNumber";
        }
        if (asLong(draft.get("branchId")) == null) {
            return "branchId";
        }
        return null;
    }

    private void mergeFields(Map<String, Object> draft, Map<String, Object> fields) {
        for (String key : List.of("fullName", "contactNumber", "parentOrGuardianName", "age", "batchName", "branchName")) {
            Object value = fields.get(key);
            if (value == null) {
                continue;
            }
            String text = value.toString().trim();
            if (!text.isEmpty()) {
                draft.put(key, value);
            }
        }
    }

    private void normalizeDraft(Map<String, Object> draft) {
        String fullName = clean(draft.get("fullName"));
        if (fullName != null) {
            draft.put("fullName", parser.cleanName(fullName));
        }
        String contact = parser.normalizeContact(clean(draft.get("contactNumber")));
        if (contact != null) {
            draft.put("contactNumber", contact);
        }
    }

    /**
     * When the teacher names one of their existing branches inside the add command,
     * bind the draft to it and remove that phrase from the extracted student name.
     */
    private void applyMentionedBranch(Map<String, Object> draft, String message, Teacher teacher) {
        if (message == null || message.isBlank()) {
            return;
        }
        String lowerMessage = message.toLowerCase(Locale.ROOT);
        Branch mentioned = branchRepository.findByTeacherId(teacher.getId()).stream()
                .sorted(Comparator.comparingInt((Branch branch) -> branch.getName().length()).reversed())
                .filter(branch -> lowerMessage.contains(branch.getName().toLowerCase(Locale.ROOT)))
                .findFirst()
                .orElse(null);
        if (mentioned == null) {
            return;
        }

        if (asLong(draft.get("branchId")) == null) {
            draft.put("branchId", mentioned.getId());
            draft.remove("branchName");
        }

        String fullName = clean(draft.get("fullName"));
        if (fullName != null) {
            String stripped = fullName.replaceAll(
                    "(?i)\\b" + Pattern.quote(mentioned.getName()) + "\\b", " ");
            draft.put("fullName", parser.normalize(stripped));
        }
    }

    private Branch matchBranch(List<Branch> branches, String query) {
        String needle = normalizeForMatch(query);
        if (needle == null) {
            return null;
        }
        List<Branch> exact = branches.stream()
                .filter(branch -> normalizeForMatch(branch.getName()) != null
                        && normalizeForMatch(branch.getName()).equals(needle))
                .toList();
        if (exact.size() == 1) {
            return exact.get(0);
        }
        List<Branch> partial = branches.stream()
                .filter(branch -> normalizeForMatch(branch.getName()) != null
                        && normalizeForMatch(branch.getName()).contains(needle))
                .toList();
        return partial.size() == 1 ? partial.get(0) : null;
    }

    private Batch matchBatch(List<Batch> batches, String query) {
        String needle = normalizeForMatch(query);
        if (needle == null) {
            return null;
        }
        List<Batch> exact = batches.stream()
                .filter(batch -> normalizeForMatch(batch.getName()) != null
                        && normalizeForMatch(batch.getName()).equals(needle))
                .toList();
        if (exact.size() == 1) {
            return exact.get(0);
        }
        List<Batch> partial = batches.stream()
                .filter(batch -> normalizeForMatch(batch.getName()) != null
                        && normalizeForMatch(batch.getName()).contains(needle))
                .toList();
        return partial.size() == 1 ? partial.get(0) : null;
    }

    private String normalizeForMatch(String value) {
        if (value == null) {
            return null;
        }
        String normalized = parser.normalize(value).toLowerCase(Locale.ROOT)
                .replaceAll("\\b(?:branch|batch|class|group)\\b", " ")
                .replaceAll("\\s+", " ")
                .trim();
        return normalized.isEmpty() ? null : normalized;
    }

    private String joinBranchNames(List<Branch> branches) {
        return branches.stream().map(Branch::getName).collect(Collectors.joining(", "));
    }

    private String stripFindPrefix(String message) {
        String query = parser.normalize(message)
                .replaceAll("(?i)^(?:find|search(?:\\s+for)?|look\\s*up|show(?:\\s+me)?|get|view)\\s+"
                        + "(?:a\\s+|the\\s+|my\\s+)?(?:student\\s+)?", "")
                .trim();
        String cleaned = parser.cleanName(query);
        return cleaned.isBlank() ? null : cleaned;
    }

    private Map<String, Object> readPayload(PendingAction action) {
        try {
            return objectMapper.readValue(action.getPayloadJson(),
                    new TypeReference<LinkedHashMap<String, Object>>() {
                    });
        } catch (Exception ex) {
            log.warn("event=pending_action_payload_unreadable actionId={}", action.getId());
            return new LinkedHashMap<>();
        }
    }

    private String writePayload(Map<String, Object> payload) {
        try {
            return objectMapper.writeValueAsString(payload);
        } catch (Exception ex) {
            throw new BusinessRuleException("I couldn't prepare that action. Please try again.");
        }
    }

    private Map<String, Object> meta(String actionType, Long actionId, PendingActionStatus status) {
        Map<String, Object> meta = new LinkedHashMap<>();
        meta.put("intent", actionType);
        meta.put("actionId", actionId);
        meta.put("status", status.name());
        return meta;
    }

    private LocalDateTime nextExpiry() {
        return LocalDateTime.now().plusMinutes(Math.max(1, pendingActionTtlMinutes));
    }

    private String clean(Object value) {
        if (value == null) {
            return null;
        }
        String text = value.toString().trim();
        return text.isEmpty() ? null : text;
    }

    private Long asLong(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Number number) {
            return number.longValue();
        }
        try {
            return Long.valueOf(value.toString().trim());
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private Integer asInteger(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Number number) {
            return number.intValue();
        }
        try {
            return Integer.valueOf(value.toString().trim());
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private String safeName(String name) {
        return name == null ? "the student" : name;
    }

    private String truncate(String value, int max) {
        return value.length() <= max ? value : value.substring(0, max);
    }

    private String helpText() {
        return "I can manage your student records. Try: \"Add a student named Ananya with contact number "
                + "9876543210\", \"Show my students\", \"Find Ananya\", or \"How many students do I have?\" "
                + "For attendance, fees, and schedules, use the dashboard.";
    }
}
