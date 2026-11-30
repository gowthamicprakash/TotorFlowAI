package com.tutorflow.backend.chat;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tutorflow.backend.ai.AiIntentService;
import com.tutorflow.backend.ai.IntentClassification;
import com.tutorflow.backend.ai.IntentClassificationContext;
import com.tutorflow.backend.ai.IntentType;
import com.tutorflow.backend.ai.StudentCommandParser;
import com.tutorflow.backend.dto.BranchDTO;
import com.tutorflow.backend.dto.BulkTransferResultDTO;
import com.tutorflow.backend.dto.StudentDTO;
import com.tutorflow.backend.entity.Batch;
import com.tutorflow.backend.entity.Branch;
import com.tutorflow.backend.entity.BranchStatus;
import com.tutorflow.backend.entity.Conversation;
import com.tutorflow.backend.entity.PendingAction;
import com.tutorflow.backend.entity.PendingActionStatus;
import com.tutorflow.backend.entity.StudentStatus;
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
    private static final String ACTION_WITHDRAW_STUDENT = "WITHDRAW_STUDENT";
    private static final String ACTION_RESTORE_STUDENT = "RESTORE_STUDENT";
    private static final String ACTION_TRANSFER_STUDENT = "TRANSFER_STUDENT";
    private static final String ACTION_BULK_TRANSFER = "TRANSFER_STUDENTS_BULK";
    private static final String ACTION_ARCHIVE_BRANCH = "ARCHIVE_BRANCH";
    private static final String ACTION_RESTORE_BRANCH = "RESTORE_BRANCH";
    private static final String ACTION_UPDATE_STUDENT_PHONE = "UPDATE_STUDENT_PHONE";
    private static final String ACTION_UPDATE_BRANCH_ADDRESS = "UPDATE_BRANCH_ADDRESS";

    private final PendingActionRepository pendingActionRepository;
    private final BranchRepository branchRepository;
    private final BatchRepository batchRepository;
    private final AiIntentService intentService;
    private final StudentCommandParser parser;
    private final StudentToolbox studentToolbox;
    private final BranchToolbox branchToolbox;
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
            case LIST_WITHDRAWN_STUDENTS -> listWithdrawnStudents(teacher);
            case FIND_STUDENT -> findStudent(teacher, message, classification);
            case COUNT_STUDENTS -> countStudents(teacher, classification);
            case UPDATE_STUDENT -> beginUpdateStudentPhone(conversation, teacher, classification.fields());
            case WITHDRAW_STUDENT -> beginWithdrawStudent(conversation, teacher, classification.fields());
            case RESTORE_STUDENT -> beginRestoreStudent(conversation, teacher, classification.fields());
            case TRANSFER_STUDENT -> beginTransferStudent(conversation, teacher, classification.fields());
            case TRANSFER_STUDENTS_BULK -> beginBulkTransfer(conversation, teacher, classification.fields());
            case CREATE_BRANCH -> createBranch(teacher, classification.fields());
            case LIST_BRANCHES -> listBranches(teacher);
            case UPDATE_BRANCH_ADDRESS -> beginUpdateBranchAddress(conversation, teacher, classification.fields());
            case ARCHIVE_BRANCH -> beginArchiveBranch(conversation, teacher, classification.fields());
            case RESTORE_BRANCH -> beginRestoreBranch(conversation, teacher, classification.fields());
            case HELP -> AssistantReply.of(helpText(), ChatOutcome.INFO);
            case GREETING -> AssistantReply.of(greetingText(), ChatOutcome.INFO);
            case CONFIRM -> AssistantReply.of(
                    "There is no pending action to confirm right now.", ChatOutcome.INFO);
            case CANCEL -> AssistantReply.of(
                    "There is nothing to cancel right now.", ChatOutcome.INFO);
            default -> AssistantReply.of(
                    "I didn't catch that. I can add, update, withdraw, restore and transfer students, "
                            + "manage branches, and answer questions about your academy. "
                            + "Attendance, fees and schedules are available on the dashboard.",
                    ChatOutcome.INFO);
        };
    }

    // ------------------------------------------------------------------
    // Add student (Phase 1 flow)
    // ------------------------------------------------------------------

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
        if (ACTION_UPDATE_STUDENT_PHONE.equals(action.getActionType())) {
            return handlePhoneCollection(conversation, teacher, action, message, classification);
        }
        if (ACTION_UPDATE_BRANCH_ADDRESS.equals(action.getActionType())) {
            return handleAddressCollection(conversation, teacher, action, message, classification);
        }
        if (ACTION_RESTORE_STUDENT.equals(action.getActionType())) {
            return handleRestoreBranchCollection(conversation, teacher, action, message, classification);
        }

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
            List<Branch> branches = activeBranches(teacher);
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

    private AssistantReply evaluateAddStudent(PendingAction action, Teacher teacher, String preface) {
        Map<String, Object> draft = readPayload(action);
        normalizeDraft(draft);
        List<Branch> branches = activeBranches(teacher);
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
                    notes.add("I couldn't find an active branch called \"" + branchName + "\".");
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
            return new AssistantReply("You need at least one active branch before I can add a student. "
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
                meta(action.getActionType(), action.getId(), PendingActionStatus.COLLECTING));
    }

    // ------------------------------------------------------------------
    // Confirmation and execution
    // ------------------------------------------------------------------

    private AssistantReply handleConfirmation(Teacher teacher, PendingAction action,
                                              IntentClassification classification) {
        String actionType = action.getActionType();
        Map<String, Object> meta = meta(actionType, action.getId(), PendingActionStatus.PENDING_CONFIRMATION);

        if (classification.intent() == IntentType.CANCEL) {
            action.setStatus(PendingActionStatus.CANCELLED);
            pendingActionRepository.save(action);
            meta.put("status", PendingActionStatus.CANCELLED.name());
            return new AssistantReply("Cancelled — nothing was changed.", ChatOutcome.CANCELLED, meta);
        }

        if (classification.intent() != IntentType.CONFIRM) {
            String summary = action.getSummary() == null ? "I have a pending action." : action.getSummary();
            return new AssistantReply("Just to confirm: " + summary
                    + " Please reply yes to continue or no to cancel.", ChatOutcome.CONFIRMATION, meta);
        }

        return switch (actionType) {
            case ACTION_ADD_STUDENT -> executeAddStudent(teacher, action);
            case ACTION_WITHDRAW_STUDENT -> executeWithdrawStudent(teacher, action);
            case ACTION_RESTORE_STUDENT -> executeRestoreStudent(teacher, action);
            case ACTION_TRANSFER_STUDENT -> executeTransferStudent(teacher, action);
            case ACTION_BULK_TRANSFER -> executeBulkTransfer(teacher, action);
            case ACTION_ARCHIVE_BRANCH -> executeArchiveBranch(teacher, action);
            case ACTION_RESTORE_BRANCH -> executeRestoreBranch(teacher, action);
            default -> {
                action.setStatus(PendingActionStatus.FAILED);
                pendingActionRepository.save(action);
                yield new AssistantReply("I can't execute that action.", ChatOutcome.FAILED,
                        meta(actionType, action.getId(), PendingActionStatus.FAILED));
            }
        };
    }

    private AssistantReply executeAddStudent(Teacher teacher, PendingAction action) {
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
            return failedAction(action, teacher, "I couldn't add the student: " + ex.getMessage()
                    + " Nothing was saved.", ex.getMessage());
        } catch (Exception ex) {
            log.error("event=ai_action_failed actionId={} teacherId={}", action.getId(), teacher.getId(), ex);
            return failedAction(action, teacher, "I couldn't add the student because of an unexpected error. "
                    + "Nothing was saved. Please try again.", null);
        }
    }

    private AssistantReply executeWithdrawStudent(Teacher teacher, PendingAction action) {
        Map<String, Object> payload = readPayload(action);
        Long studentId = asLong(payload.get("studentId"));
        if (studentId == null) {
            return malformedAction(action);
        }
        try {
            StudentDTO student = studentToolbox.withdrawStudent(teacher, studentId);
            completeAction(action, student.getFullName() + " withdrawn");
            Map<String, Object> meta = meta(ACTION_WITHDRAW_STUDENT, action.getId(),
                    PendingActionStatus.COMPLETED);
            meta.put("student", student);
            log.info("event=ai_action_completed actionId={} teacherId={} action=withdraw studentId={}",
                    action.getId(), teacher.getId(), studentId);
            return new AssistantReply(student.getFullName()
                    + " has been withdrawn and removed from active operations. The record remains available "
                    + "in the withdrawn students list.", ChatOutcome.COMPLETED, meta);
        } catch (BusinessRuleException | ResourceNotFoundException ex) {
            return failedAction(action, teacher,
                    "I couldn't withdraw the student: " + ex.getMessage() + " Nothing was changed.",
                    ex.getMessage());
        } catch (Exception ex) {
            log.error("event=ai_action_failed actionId={} teacherId={}", action.getId(), teacher.getId(), ex);
            return failedAction(action, teacher,
                    "I couldn't withdraw the student because of an unexpected error. Nothing was changed.",
                    null);
        }
    }

    private AssistantReply executeRestoreStudent(Teacher teacher, PendingAction action) {
        Map<String, Object> payload = readPayload(action);
        Long studentId = asLong(payload.get("studentId"));
        Long branchId = asLong(payload.get("branchId"));
        if (studentId == null) {
            return malformedAction(action);
        }
        try {
            StudentDTO student = studentToolbox.restoreStudent(teacher, studentId, branchId);
            completeAction(action, student.getFullName() + " restored");
            Map<String, Object> meta = meta(ACTION_RESTORE_STUDENT, action.getId(),
                    PendingActionStatus.COMPLETED);
            meta.put("student", student);
            log.info("event=ai_action_completed actionId={} teacherId={} action=restore studentId={}",
                    action.getId(), teacher.getId(), studentId);
            return new AssistantReply(student.getFullName() + " is active again in "
                    + student.getBranchName() + ".", ChatOutcome.COMPLETED, meta);
        } catch (BusinessRuleException | ResourceNotFoundException ex) {
            return failedAction(action, teacher,
                    "I couldn't restore the student: " + ex.getMessage() + " Nothing was changed.",
                    ex.getMessage());
        } catch (Exception ex) {
            log.error("event=ai_action_failed actionId={} teacherId={}", action.getId(), teacher.getId(), ex);
            return failedAction(action, teacher,
                    "I couldn't restore the student because of an unexpected error. Nothing was changed.",
                    null);
        }
    }

    private AssistantReply executeTransferStudent(Teacher teacher, PendingAction action) {
        Map<String, Object> payload = readPayload(action);
        Long studentId = asLong(payload.get("studentId"));
        Long toBranchId = asLong(payload.get("toBranchId"));
        String studentName = clean(payload.get("studentName"));
        String fromBranchName = clean(payload.get("fromBranchName"));
        String toBranchName = clean(payload.get("toBranchName"));
        if (studentId == null || toBranchId == null) {
            return malformedAction(action);
        }
        try {
            StudentDTO student = studentToolbox.transferStudent(teacher, studentId, toBranchId);
            completeAction(action, student.getFullName() + " transferred");
            Map<String, Object> meta = meta(ACTION_TRANSFER_STUDENT, action.getId(),
                    PendingActionStatus.COMPLETED);
            meta.put("student", student);
            log.info("event=ai_action_completed actionId={} teacherId={} action=transfer studentId={}",
                    action.getId(), teacher.getId(), studentId);
            return new AssistantReply(student.getFullName() + " has been moved from "
                    + (fromBranchName == null ? "the previous branch" : fromBranchName) + " to "
                    + (toBranchName == null ? student.getBranchName() : toBranchName)
                    + ". The transfer is recorded in the student's history.", ChatOutcome.COMPLETED, meta);
        } catch (BusinessRuleException | ResourceNotFoundException ex) {
            return failedAction(action, teacher,
                    "I couldn't transfer " + (studentName == null ? "the student" : studentName)
                            + ": " + ex.getMessage() + " Nothing was changed.", ex.getMessage());
        } catch (Exception ex) {
            log.error("event=ai_action_failed actionId={} teacherId={}", action.getId(), teacher.getId(), ex);
            return failedAction(action, teacher,
                    "I couldn't transfer the student because of an unexpected error. Nothing was changed.",
                    null);
        }
    }

    private AssistantReply executeBulkTransfer(Teacher teacher, PendingAction action) {
        Map<String, Object> payload = readPayload(action);
        Long fromBranchId = asLong(payload.get("fromBranchId"));
        Long toBranchId = asLong(payload.get("toBranchId"));
        if (fromBranchId == null || toBranchId == null) {
            return malformedAction(action);
        }
        try {
            BulkTransferResultDTO result = studentToolbox.transferAllStudents(teacher, fromBranchId, toBranchId);
            completeAction(action, result.getTransferredCount() + " students transferred");
            Map<String, Object> meta = meta(ACTION_BULK_TRANSFER, action.getId(),
                    PendingActionStatus.COMPLETED);
            meta.put("transferredCount", result.getTransferredCount());
            meta.put("fromBranch", result.getFromBranchName());
            meta.put("toBranch", result.getToBranchName());
            log.info("event=ai_action_completed actionId={} teacherId={} action=bulk_transfer count={}",
                    action.getId(), teacher.getId(), result.getTransferredCount());
            return new AssistantReply("Moved " + result.getTransferredCount() + " active "
                    + (result.getTransferredCount() == 1 ? "student" : "students") + " from "
                    + result.getFromBranchName() + " to " + result.getToBranchName()
                    + ". Each transfer is recorded in the student's history.", ChatOutcome.COMPLETED, meta);
        } catch (BusinessRuleException | ResourceNotFoundException ex) {
            return failedAction(action, teacher,
                    "I couldn't transfer the students: " + ex.getMessage() + " Nothing was changed.",
                    ex.getMessage());
        } catch (Exception ex) {
            log.error("event=ai_action_failed actionId={} teacherId={}", action.getId(), teacher.getId(), ex);
            return failedAction(action, teacher,
                    "I couldn't transfer the students because of an unexpected error. Nothing was changed.",
                    null);
        }
    }

    private AssistantReply executeArchiveBranch(Teacher teacher, PendingAction action) {
        Map<String, Object> payload = readPayload(action);
        Long branchId = asLong(payload.get("branchId"));
        if (branchId == null) {
            return malformedAction(action);
        }
        try {
            BranchDTO branch = branchToolbox.archiveBranch(teacher, branchId);
            completeAction(action, "Branch " + branch.getName() + " archived");
            Map<String, Object> meta = meta(ACTION_ARCHIVE_BRANCH, action.getId(),
                    PendingActionStatus.COMPLETED);
            meta.put("branch", branch);
            log.info("event=ai_action_completed actionId={} teacherId={} action=archive_branch branchId={}",
                    action.getId(), teacher.getId(), branchId);
            return new AssistantReply("Branch " + branch.getName() + " has been archived. It no longer "
                    + "appears in active branch selection, and its historical records are preserved.",
                    ChatOutcome.COMPLETED, meta);
        } catch (BusinessRuleException | ResourceNotFoundException ex) {
            return failedAction(action, teacher,
                    "I couldn't archive the branch: " + ex.getMessage() + " Nothing was changed.",
                    ex.getMessage());
        } catch (Exception ex) {
            log.error("event=ai_action_failed actionId={} teacherId={}", action.getId(), teacher.getId(), ex);
            return failedAction(action, teacher,
                    "I couldn't archive the branch because of an unexpected error. Nothing was changed.",
                    null);
        }
    }

    private AssistantReply executeRestoreBranch(Teacher teacher, PendingAction action) {
        Map<String, Object> payload = readPayload(action);
        Long branchId = asLong(payload.get("branchId"));
        if (branchId == null) {
            return malformedAction(action);
        }
        try {
            BranchDTO branch = branchToolbox.restoreBranch(teacher, branchId);
            completeAction(action, "Branch " + branch.getName() + " restored");
            Map<String, Object> meta = meta(ACTION_RESTORE_BRANCH, action.getId(),
                    PendingActionStatus.COMPLETED);
            meta.put("branch", branch);
            log.info("event=ai_action_completed actionId={} teacherId={} action=restore_branch branchId={}",
                    action.getId(), teacher.getId(), branchId);
            return new AssistantReply("Branch " + branch.getName() + " is active again and can accept "
                    + "students.", ChatOutcome.COMPLETED, meta);
        } catch (BusinessRuleException | ResourceNotFoundException ex) {
            return failedAction(action, teacher,
                    "I couldn't restore the branch: " + ex.getMessage() + " Nothing was changed.",
                    ex.getMessage());
        } catch (Exception ex) {
            log.error("event=ai_action_failed actionId={} teacherId={}", action.getId(), teacher.getId(), ex);
            return failedAction(action, teacher,
                    "I couldn't restore the branch because of an unexpected error. Nothing was changed.",
                    null);
        }
    }

    private AssistantReply failedAction(PendingAction action, Teacher teacher, String message, String reason) {
        action.setStatus(PendingActionStatus.FAILED);
        pendingActionRepository.save(action);
        Map<String, Object> meta = meta(action.getActionType(), action.getId(), PendingActionStatus.FAILED);
        if (reason != null) {
            meta.put("error", reason);
        }
        log.warn("event=ai_action_failed actionId={} teacherId={} reason={}",
                action.getId(), teacher.getId(), reason);
        return new AssistantReply(message, ChatOutcome.FAILED, meta);
    }

    private AssistantReply malformedAction(PendingAction action) {
        action.setStatus(PendingActionStatus.FAILED);
        pendingActionRepository.save(action);
        return new AssistantReply("That pending action is incomplete, so nothing was changed.",
                ChatOutcome.FAILED, meta(action.getActionType(), action.getId(), PendingActionStatus.FAILED));
    }

    private void completeAction(PendingAction action, String summary) {
        action.setStatus(PendingActionStatus.COMPLETED);
        action.setSummary(truncate(summary, 900));
        pendingActionRepository.save(action);
    }

    // ------------------------------------------------------------------
    // Withdraw / restore / transfer students
    // ------------------------------------------------------------------

    private AssistantReply beginWithdrawStudent(Conversation conversation, Teacher teacher,
                                                Map<String, Object> fields) {
        String name = clean(fields.get("studentName"));
        if (name == null) {
            return AssistantReply.of("Which student should I withdraw from active operations?",
                    ChatOutcome.CLARIFICATION);
        }

        List<StudentDTO> matches = resolveStudents(teacher, name, StudentStatus.ACTIVE);
        if (matches.isEmpty()) {
            List<StudentDTO> withdrawn = resolveStudents(teacher, name, StudentStatus.WITHDRAWN);
            if (!withdrawn.isEmpty()) {
                return AssistantReply.of(withdrawn.get(0).getFullName()
                        + " is already withdrawn.", ChatOutcome.INFO);
            }
            return AssistantReply.of("I couldn't find an active student named \"" + name + "\".",
                    ChatOutcome.INFO);
        }
        if (matches.size() > 1) {
            return ambiguousStudents(name, matches);
        }

        StudentDTO student = matches.get(0);
        PendingAction action = pendingConfirmation(conversation, teacher, ACTION_WITHDRAW_STUDENT,
                Map.of("studentId", student.getId(), "studentName", student.getFullName()),
                "I'll mark " + student.getFullName() + " (" + student.getBranchName()
                        + ") as withdrawn. The student record and its history stay available for reporting.");
        return pendingReply(action, "I'll mark " + student.getFullName() + " ("
                + student.getBranchName() + ") as withdrawn. Their record and history stay available. "
                + "Should I proceed?");
    }

    private AssistantReply beginRestoreStudent(Conversation conversation, Teacher teacher,
                                               Map<String, Object> fields) {
        String name = clean(fields.get("studentName"));
        if (name == null) {
            return AssistantReply.of("Which withdrawn student should I restore?", ChatOutcome.CLARIFICATION);
        }

        List<StudentDTO> matches = resolveStudents(teacher, name, StudentStatus.WITHDRAWN);
        if (matches.isEmpty()) {
            List<StudentDTO> active = resolveStudents(teacher, name, StudentStatus.ACTIVE);
            if (!active.isEmpty()) {
                return AssistantReply.of(active.get(0).getFullName() + " is already active.",
                        ChatOutcome.INFO);
            }
            return AssistantReply.of("I couldn't find a withdrawn student named \"" + name + "\".",
                    ChatOutcome.INFO);
        }
        if (matches.size() > 1) {
            return ambiguousStudents(name, matches);
        }

        StudentDTO student = matches.get(0);
        Branch current = branchRepository.findByIdAndTeacherId(student.getBranchId(), teacher.getId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Branch not found with id: " + student.getBranchId()));

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("studentId", student.getId());
        payload.put("studentName", student.getFullName());

        if (current.getStatus() != BranchStatus.ACTIVE) {
            PendingAction action = pendingCollecting(conversation, teacher, ACTION_RESTORE_STUDENT, payload,
                    "Which active branch should I restore " + student.getFullName() + " to? "
                            + "Their original branch (" + current.getName()
                            + ") is archived. You have: " + joinBranchNames(activeBranches(teacher)) + ".");
            return askingReply(action, "Which active branch should I restore " + student.getFullName()
                    + " to? Their original branch (" + current.getName()
                    + ") is archived. You have: " + joinBranchNames(activeBranches(teacher)) + ".");
        }

        String summary = "I'll restore " + student.getFullName() + " as an active student in "
                + current.getName() + ".";
        PendingAction action = pendingConfirmation(conversation, teacher, ACTION_RESTORE_STUDENT,
                payload, summary);
        return pendingReply(action, summary + " Should I proceed?");
    }

    private AssistantReply handleRestoreBranchCollection(Conversation conversation, Teacher teacher,
                                                        PendingAction action, String message,
                                                        IntentClassification classification) {
        if (classification.intent() == IntentType.CANCEL) {
            action.setStatus(PendingActionStatus.CANCELLED);
            pendingActionRepository.save(action);
            return cancelledReply(action);
        }
        if (isTaskSwitch(classification.intent())) {
            action.setStatus(PendingActionStatus.CANCELLED);
            pendingActionRepository.save(action);
            AssistantReply reply = handleIntent(conversation, teacher, message, classification);
            return new AssistantReply("I cancelled the restore request. " + reply.content(),
                    reply.outcome(), reply.metadata());
        }

        Map<String, Object> draft = readPayload(action);
        List<Branch> branches = activeBranches(teacher);
        Branch matched = matchBranch(branches, message);
        if (matched == null) {
            return askForDetail(action, draft, "Which active branch should I use? You have: "
                    + joinBranchNames(branches) + ".");
        }

        draft.put("branchId", matched.getId());
        draft.put("branchName", matched.getName());
        String studentName = clean(draft.get("studentName"));
        String summary = "I'll restore " + (studentName == null ? "this student" : studentName)
                + " as an active student in " + matched.getName() + ".";
        action.setStatus(PendingActionStatus.PENDING_CONFIRMATION);
        action.setPayloadJson(writePayload(draft));
        action.setSummary(summary);
        action.setExpiresAt(nextExpiry());
        pendingActionRepository.save(action);
        return new AssistantReply(summary + " Should I proceed?", ChatOutcome.CONFIRMATION,
                meta(ACTION_RESTORE_STUDENT, action.getId(), PendingActionStatus.PENDING_CONFIRMATION));
    }

    private AssistantReply beginTransferStudent(Conversation conversation, Teacher teacher,
                                                Map<String, Object> fields) {
        String name = clean(fields.get("studentName"));
        String toBranchName = clean(fields.get("toBranchName"));
        String fromBranchName = clean(fields.get("fromBranchName"));

        if (name == null) {
            return AssistantReply.of("Which student would you like to transfer?", ChatOutcome.CLARIFICATION);
        }
        List<StudentDTO> matches = resolveStudents(teacher, name, null);
        if (matches.isEmpty()) {
            return AssistantReply.of("I couldn't find a student named \"" + name + "\".", ChatOutcome.INFO);
        }
        if (matches.size() > 1) {
            return ambiguousStudents(name, matches);
        }
        StudentDTO student = matches.get(0);
        if (student.getStatus() != StudentStatus.ACTIVE) {
            return AssistantReply.of(student.getFullName() + " is withdrawn. Restore the student "
                    + "before transferring them.", ChatOutcome.INFO);
        }
        if (toBranchName == null) {
            return AssistantReply.of("Which branch should I transfer " + student.getFullName()
                    + " to? You have: " + joinBranchNames(activeBranches(teacher)) + ".",
                    ChatOutcome.CLARIFICATION);
        }

        List<Branch> active = activeBranches(teacher);
        Branch target = matchBranch(active, toBranchName);
        if (target == null) {
            return AssistantReply.of("I couldn't find an active branch called \"" + toBranchName
                    + "\". You have: " + joinBranchNames(active) + ".", ChatOutcome.INFO);
        }

        Branch current = branchRepository.findByIdAndTeacherId(student.getBranchId(), teacher.getId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Branch not found with id: " + student.getBranchId()));
        if (fromBranchName != null) {
            Branch mentionedFrom = matchBranch(branchRepository.findByTeacherId(teacher.getId()), fromBranchName);
            if (mentionedFrom == null || !mentionedFrom.getId().equals(current.getId())) {
                return AssistantReply.of(student.getFullName() + " is currently in " + current.getName()
                        + ", so I can't move them from " + fromBranchName + ".", ChatOutcome.INFO);
            }
        }
        if (current.getId().equals(target.getId())) {
            return AssistantReply.of(student.getFullName() + " is already in " + target.getName() + ".",
                    ChatOutcome.INFO);
        }

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("studentId", student.getId());
        payload.put("studentName", student.getFullName());
        payload.put("fromBranchId", current.getId());
        payload.put("fromBranchName", current.getName());
        payload.put("toBranchId", target.getId());
        payload.put("toBranchName", target.getName());

        String summary = "I'll move " + student.getFullName() + " from " + current.getName()
                + " to " + target.getName() + ". Attendance and fee history stay with the academy.";
        PendingAction action = pendingConfirmation(conversation, teacher, ACTION_TRANSFER_STUDENT,
                payload, summary);
        return pendingReply(action, summary + " Should I proceed?");
    }

    private AssistantReply beginBulkTransfer(Conversation conversation, Teacher teacher,
                                             Map<String, Object> fields) {
        String fromName = clean(fields.get("fromBranchName"));
        String toName = clean(fields.get("toBranchName"));
        if (fromName == null || toName == null) {
            return AssistantReply.of("Tell me the source and destination branches, for example: "
                    + "\"Transfer all eligible students from Chennai to Hyderabad\".", ChatOutcome.CLARIFICATION);
        }

        List<Branch> all = branchRepository.findByTeacherId(teacher.getId());
        Branch from = matchBranch(all, fromName);
        if (from == null) {
            return AssistantReply.of("I couldn't find a branch called \"" + fromName + "\".",
                    ChatOutcome.INFO);
        }
        List<Branch> active = activeBranches(teacher);
        Branch to = matchBranch(active, toName);
        if (to == null) {
            return AssistantReply.of("I couldn't find an active branch called \"" + toName
                    + "\". You have: " + joinBranchNames(active) + ".", ChatOutcome.INFO);
        }
        if (from.getId().equals(to.getId())) {
            return AssistantReply.of("Source and destination branches must be different.",
                    ChatOutcome.INFO);
        }

        List<StudentDTO> eligible = studentToolbox.listStudentsByBranch(teacher, from.getId());
        if (eligible.isEmpty()) {
            return AssistantReply.of("There are no active students in " + from.getName()
                    + " to transfer.", ChatOutcome.INFO);
        }

        String names = eligible.stream().limit(10).map(StudentDTO::getFullName)
                .collect(Collectors.joining(", "));
        if (eligible.size() > 10) {
            names += " and " + (eligible.size() - 10) + " more";
        }

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("fromBranchId", from.getId());
        payload.put("toBranchId", to.getId());
        payload.put("fromBranchName", from.getName());
        payload.put("toBranchName", to.getName());
        payload.put("studentIds", eligible.stream().map(StudentDTO::getId).toList());

        String summary = "I'll transfer " + eligible.size() + " active "
                + (eligible.size() == 1 ? "student" : "students") + " from " + from.getName()
                + " to " + to.getName() + ": " + names
                + ". Withdrawn students stay unchanged.";
        PendingAction action = pendingConfirmation(conversation, teacher, ACTION_BULK_TRANSFER,
                payload, summary);
        return pendingReply(action, summary + " Should I proceed?");
    }

    // ------------------------------------------------------------------
    // Branch operations
    // ------------------------------------------------------------------

    private AssistantReply createBranch(Teacher teacher, Map<String, Object> fields) {
        String name = clean(fields.get("branchName"));
        String city = clean(fields.get("city"));
        if (name == null && city == null) {
            return AssistantReply.of("What should I call the new branch, and which city is it in?",
                    ChatOutcome.CLARIFICATION);
        }
        String branchName = name == null ? city : name;
        try {
            BranchDTO branch = branchToolbox.createBranch(teacher, branchName, city, null);
            Map<String, Object> meta = new LinkedHashMap<>();
            meta.put("intent", "CREATE_BRANCH");
            meta.put("branch", branch);
            return new AssistantReply("Branch " + branch.getName() + " created with code "
                    + branch.getBranchCode() + ". Students can now be assigned to it.",
                    ChatOutcome.COMPLETED, meta);
        } catch (BusinessRuleException ex) {
            return AssistantReply.of("I couldn't create the branch: " + ex.getMessage(),
                    ChatOutcome.FAILED);
        }
    }

    private AssistantReply listBranches(Teacher teacher) {
        List<BranchDTO> branches = branchToolbox.listBranches(teacher);
        if (branches.isEmpty()) {
            return AssistantReply.of("You don't have any active branches yet.", ChatOutcome.INFO);
        }
        String summary = branches.stream()
                .map(branch -> branch.getName() + " (" + branch.getBranchCode() + ", "
                        + branch.getActiveStudentCount() + " active "
                        + (branch.getActiveStudentCount() == 1 ? "student" : "students") + ")")
                .collect(Collectors.joining("; "));
        Map<String, Object> meta = new LinkedHashMap<>();
        meta.put("intent", "LIST_BRANCHES");
        meta.put("count", branches.size());
        meta.put("branches", branches);
        return new AssistantReply("You have " + branches.size() + " active "
                + (branches.size() == 1 ? "branch" : "branches") + ": " + summary + ".",
                ChatOutcome.INFO, meta);
    }

    private AssistantReply beginArchiveBranch(Conversation conversation, Teacher teacher,
                                              Map<String, Object> fields) {
        String name = clean(fields.get("branchName"));
        if (name == null) {
            return AssistantReply.of("Which branch should I archive?", ChatOutcome.CLARIFICATION);
        }
        Branch branch = matchBranch(branchRepository.findByTeacherId(teacher.getId()), name);
        if (branch == null) {
            return AssistantReply.of("I couldn't find a branch called \"" + name + "\".", ChatOutcome.INFO);
        }
        if (branch.getStatus() == BranchStatus.ARCHIVED) {
            return AssistantReply.of("Branch " + branch.getName() + " is already archived.",
                    ChatOutcome.INFO);
        }

        long activeStudents = branchToolbox.countActiveStudents(teacher, branch.getId());
        if (activeStudents > 0) {
            return new AssistantReply("Branch " + branch.getName() + " still has " + activeStudents
                    + " active " + (activeStudents == 1 ? "student" : "students")
                    + ". Transfer or withdraw them before archiving the branch.", ChatOutcome.FAILED,
                    Map.of("intent", "ARCHIVE_BRANCH", "activeStudents", activeStudents));
        }
        long activeBranches = branchRepository.countByTeacherIdAndStatus(
                teacher.getId(), BranchStatus.ACTIVE);
        if (activeBranches <= 1) {
            return AssistantReply.of("Your academy must keep at least one active branch. "
                    + "Create another branch before archiving this one.", ChatOutcome.FAILED);
        }

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("branchId", branch.getId());
        payload.put("branchName", branch.getName());
        String summary = "I'll archive branch " + branch.getName()
                + ". It will be removed from active branch selection, and its historical records are preserved.";
        PendingAction action = pendingConfirmation(conversation, teacher, ACTION_ARCHIVE_BRANCH,
                payload, summary);
        return pendingReply(action, summary + " Should I proceed?");
    }

    private AssistantReply beginRestoreBranch(Conversation conversation, Teacher teacher,
                                              Map<String, Object> fields) {
        String name = clean(fields.get("branchName"));
        if (name == null) {
            return AssistantReply.of("Which archived branch should I restore?", ChatOutcome.CLARIFICATION);
        }
        Branch branch = matchBranch(branchRepository.findByTeacherId(teacher.getId()), name);
        if (branch == null) {
            return AssistantReply.of("I couldn't find a branch called \"" + name + "\".", ChatOutcome.INFO);
        }
        if (branch.getStatus() == BranchStatus.ACTIVE) {
            return AssistantReply.of("Branch " + branch.getName() + " is already active.",
                    ChatOutcome.INFO);
        }

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("branchId", branch.getId());
        payload.put("branchName", branch.getName());
        String summary = "I'll restore branch " + branch.getName()
                + " and make it available for student assignments again.";
        PendingAction action = pendingConfirmation(conversation, teacher, ACTION_RESTORE_BRANCH,
                payload, summary);
        return pendingReply(action, summary + " Should I proceed?");
    }

    private AssistantReply beginUpdateBranchAddress(Conversation conversation, Teacher teacher,
                                                    Map<String, Object> fields) {
        String name = clean(fields.get("branchName"));
        String address = clean(fields.get("address"));
        if (name == null) {
            return AssistantReply.of("Which branch's address should I update?", ChatOutcome.CLARIFICATION);
        }
        Branch branch = matchBranch(branchRepository.findByTeacherId(teacher.getId()), name);
        if (branch == null) {
            return AssistantReply.of("I couldn't find a branch called \"" + name + "\".", ChatOutcome.INFO);
        }

        if (address == null) {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("branchId", branch.getId());
            payload.put("branchName", branch.getName());
            PendingAction action = pendingCollecting(conversation, teacher,
                    ACTION_UPDATE_BRANCH_ADDRESS, payload,
                    "What is the new address for " + branch.getName() + "?");
            return askingReply(action, "What is the new address for " + branch.getName() + "?");
        }

        return updateBranchAddress(teacher, branch.getId(), address);
    }

    private AssistantReply handleAddressCollection(Conversation conversation, Teacher teacher,
                                                   PendingAction action, String message,
                                                   IntentClassification classification) {
        if (classification.intent() == IntentType.CANCEL) {
            action.setStatus(PendingActionStatus.CANCELLED);
            pendingActionRepository.save(action);
            return cancelledReply(action);
        }
        if (isTaskSwitch(classification.intent())) {
            action.setStatus(PendingActionStatus.CANCELLED);
            pendingActionRepository.save(action);
            AssistantReply reply = handleIntent(conversation, teacher, message, classification);
            return new AssistantReply("I cancelled the address update. " + reply.content(),
                    reply.outcome(), reply.metadata());
        }

        String address = parser.normalize(message);
        if (address.isBlank()) {
            return AssistantReply.of("Please share the new branch address.", ChatOutcome.CLARIFICATION);
        }
        Map<String, Object> payload = readPayload(action);
        Long branchId = asLong(payload.get("branchId"));
        if (branchId == null) {
            return malformedAction(action);
        }
        AssistantReply reply = updateBranchAddress(teacher, branchId, address);
        if (reply.outcome() == ChatOutcome.COMPLETED) {
            completeAction(action, "Branch address updated");
        } else {
            action.setStatus(PendingActionStatus.FAILED);
            pendingActionRepository.save(action);
        }
        return reply;
    }

    private AssistantReply updateBranchAddress(Teacher teacher, Long branchId, String address) {
        try {
            BranchDTO branch = branchToolbox.updateAddress(teacher, branchId, address);
            Map<String, Object> meta = new LinkedHashMap<>();
            meta.put("intent", "UPDATE_BRANCH_ADDRESS");
            meta.put("branch", branch);
            return new AssistantReply("The address for " + branch.getName() + " is now "
                    + branch.getAddress() + ".", ChatOutcome.COMPLETED, meta);
        } catch (BusinessRuleException | ResourceNotFoundException ex) {
            return AssistantReply.of("I couldn't update the branch address: " + ex.getMessage(),
                    ChatOutcome.FAILED);
        }
    }

    // ------------------------------------------------------------------
    // Student updates
    // ------------------------------------------------------------------

    private AssistantReply beginUpdateStudentPhone(Conversation conversation, Teacher teacher,
                                                   Map<String, Object> fields) {
        String name = clean(fields.get("studentName"));
        String contact = parser.normalizeContact(clean(fields.get("contactNumber")));
        if (name == null) {
            return AssistantReply.of("Which student's phone number should I update?",
                    ChatOutcome.CLARIFICATION);
        }
        List<StudentDTO> matches = resolveStudents(teacher, name, StudentStatus.ACTIVE);
        if (matches.isEmpty()) {
            return AssistantReply.of("I couldn't find an active student named \"" + name + "\".",
                    ChatOutcome.INFO);
        }
        if (matches.size() > 1) {
            return ambiguousStudents(name, matches);
        }

        StudentDTO student = matches.get(0);
        if (contact == null) {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("studentId", student.getId());
            payload.put("studentName", student.getFullName());
            PendingAction action = pendingCollecting(conversation, teacher,
                    ACTION_UPDATE_STUDENT_PHONE, payload,
                    "What is the new phone number for " + student.getFullName() + "?");
            return askingReply(action, "What is the new phone number for " + student.getFullName() + "?");
        }
        if (!parser.isValidContact(contact)) {
            return AssistantReply.of("That phone number looks incomplete. Please share the full number.",
                    ChatOutcome.CLARIFICATION);
        }
        return updateStudentPhone(teacher, student.getId(), contact);
    }

    private AssistantReply handlePhoneCollection(Conversation conversation, Teacher teacher,
                                                 PendingAction action, String message,
                                                 IntentClassification classification) {
        if (classification.intent() == IntentType.CANCEL) {
            action.setStatus(PendingActionStatus.CANCELLED);
            pendingActionRepository.save(action);
            return cancelledReply(action);
        }
        if (isTaskSwitch(classification.intent())) {
            action.setStatus(PendingActionStatus.CANCELLED);
            pendingActionRepository.save(action);
            AssistantReply reply = handleIntent(conversation, teacher, message, classification);
            return new AssistantReply("I cancelled the phone update. " + reply.content(),
                    reply.outcome(), reply.metadata());
        }

        Map<String, Object> payload = readPayload(action);
        Long studentId = asLong(payload.get("studentId"));
        String studentName = clean(payload.get("studentName"));
        if (studentId == null) {
            return malformedAction(action);
        }

        String contact = parser.normalizeContact(message);
        if (!parser.isValidContact(contact)) {
            return askForDetail(action, payload, "That phone number looks incomplete. What is "
                    + safeName(studentName) + "'s full phone number?");
        }

        AssistantReply reply = updateStudentPhone(teacher, studentId, contact);
        if (reply.outcome() == ChatOutcome.COMPLETED) {
            completeAction(action, (studentName == null ? "Student" : studentName) + " phone updated");
        } else {
            action.setStatus(PendingActionStatus.FAILED);
            pendingActionRepository.save(action);
        }
        return reply;
    }

    private AssistantReply updateStudentPhone(Teacher teacher, Long studentId, String contact) {
        try {
            StudentDTO student = studentToolbox.updateContactNumber(teacher, studentId, contact);
            Map<String, Object> meta = new LinkedHashMap<>();
            meta.put("intent", "UPDATE_STUDENT");
            meta.put("student", student);
            return new AssistantReply(student.getFullName() + "'s phone number is now "
                    + student.getContactNumber() + ".", ChatOutcome.COMPLETED, meta);
        } catch (BusinessRuleException | ResourceNotFoundException ex) {
            return AssistantReply.of("I couldn't update the phone number: " + ex.getMessage(),
                    ChatOutcome.FAILED);
        }
    }

    // ------------------------------------------------------------------
    // Read operations
    // ------------------------------------------------------------------

    private AssistantReply listStudents(Teacher teacher) {
        List<StudentDTO> students = studentToolbox.listStudents(teacher);
        if (students.isEmpty()) {
            return AssistantReply.of("You don't have any active students yet. Try: \"Add a student named "
                    + "Ananya with contact number 9876543210\".", ChatOutcome.INFO);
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
                + (students.size() == 1 ? " active student: " : " active students: ") + names + ".",
                ChatOutcome.INFO, meta);
    }

    private AssistantReply listWithdrawnStudents(Teacher teacher) {
        List<StudentDTO> students = studentToolbox.listWithdrawnStudents(teacher);
        Map<String, Object> meta = new LinkedHashMap<>();
        meta.put("intent", "LIST_WITHDRAWN_STUDENTS");
        meta.put("count", students.size());
        meta.put("students", students);
        if (students.isEmpty()) {
            return new AssistantReply("There are no withdrawn students in your academy.",
                    ChatOutcome.INFO, meta);
        }
        String names = students.stream().limit(10).map(StudentDTO::getFullName)
                .collect(Collectors.joining(", "));
        if (students.size() > 10) {
            names += " and " + (students.size() - 10) + " more";
        }
        return new AssistantReply("You have " + students.size() + " withdrawn "
                + (students.size() == 1 ? "student: " : "students: ") + names + ".",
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
                    + student.getContactNumber() + ", branch " + student.getBranchName()
                    + ", status " + student.getStatus() + ".", ChatOutcome.INFO, meta);
        }

        String names = matches.stream().map(StudentDTO::getFullName).collect(Collectors.joining(", "));
        return new AssistantReply("I found " + matches.size() + " students matching \"" + query + "\": "
                + names + ". Which one did you mean?", ChatOutcome.CLARIFICATION, meta);
    }

    private AssistantReply countStudents(Teacher teacher, IntentClassification classification) {
        String statusValue = classification.stringField("status");
        String branchName = classification.stringField("branchName");
        StudentStatus status = "WITHDRAWN".equalsIgnoreCase(statusValue)
                ? StudentStatus.WITHDRAWN : StudentStatus.ACTIVE;

        Map<String, Object> meta = new LinkedHashMap<>();
        meta.put("intent", "COUNT_STUDENTS");
        meta.put("status", status.name());

        Branch branch = null;
        if (branchName != null && !branchName.isBlank()) {
            branch = matchBranch(branchRepository.findByTeacherId(teacher.getId()), branchName);
            if (branch == null) {
                return AssistantReply.of("I couldn't find a branch called \"" + branchName + "\".",
                        ChatOutcome.INFO);
            }
            meta.put("branch", branch.getName());
        }

        long count = branch == null
                ? studentToolbox.countStudents(teacher, status)
                : studentToolbox.countStudentsInBranch(teacher, branch.getId(), status);
        meta.put("count", count);

        if (branch == null && status == StudentStatus.ACTIVE) {
            if (count == 0) {
                return new AssistantReply("You don't have any students yet.", ChatOutcome.INFO, meta);
            }
            return new AssistantReply("You have " + count + (count == 1 ? " student." : " students."),
                    ChatOutcome.INFO, meta);
        }

        String scope = branch == null ? "your academy" : branch.getName();
        String statusLabel = status == StudentStatus.ACTIVE ? "active " : "withdrawn ";
        if (count == 0) {
            return new AssistantReply("There are no " + statusLabel + "students in " + scope + ".",
                    ChatOutcome.INFO, meta);
        }
        return new AssistantReply("You have " + count + " " + statusLabel
                + (count == 1 ? "student" : "students") + " in " + scope + ".",
                ChatOutcome.INFO, meta);
    }

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    private List<StudentDTO> resolveStudents(Teacher teacher, String name, StudentStatus status) {
        String query = clean(name);
        if (query == null) {
            return List.of();
        }
        List<StudentDTO> matches = studentToolbox.findStudents(teacher, query);
        if (status != null) {
            matches = matches.stream().filter(student -> student.getStatus() == status).toList();
        }
        String needle = normalizeForMatch(query);
        if (needle != null) {
            List<StudentDTO> exact = matches.stream()
                    .filter(student -> needle.equals(normalizeForMatch(student.getFullName())))
                    .toList();
            if (!exact.isEmpty()) {
                return exact;
            }
        }
        return matches;
    }

    private AssistantReply ambiguousStudents(String name, List<StudentDTO> matches) {
        String options = matches.stream()
                .map(student -> student.getFullName() + " (" + student.getBranchName()
                        + (student.getStatus() == StudentStatus.WITHDRAWN ? ", withdrawn" : "") + ")")
                .collect(Collectors.joining(", "));
        Map<String, Object> meta = new LinkedHashMap<>();
        meta.put("intent", "CLARIFICATION");
        meta.put("candidates", matches);
        return new AssistantReply("I found " + matches.size() + " students matching \"" + name
                + "\": " + options + ". Please use the full name so I pick the right student.",
                ChatOutcome.CLARIFICATION, meta);
    }

    private PendingAction pendingConfirmation(Conversation conversation, Teacher teacher, String actionType,
                                              Map<String, Object> payload, String summary) {
        PendingAction action = PendingAction.builder()
                .teacher(teacher)
                .conversation(conversation)
                .actionType(actionType)
                .status(PendingActionStatus.PENDING_CONFIRMATION)
                .summary(truncate(summary, 900))
                .payloadJson(writePayload(payload))
                .expiresAt(nextExpiry())
                .build();
        pendingActionRepository.save(action);
        log.info("event=ai_action_prepared actionId={} teacherId={} actionType={}",
                action.getId(), teacher.getId(), actionType);
        return action;
    }

    private PendingAction pendingCollecting(Conversation conversation, Teacher teacher, String actionType,
                                            Map<String, Object> payload, String summary) {
        PendingAction action = PendingAction.builder()
                .teacher(teacher)
                .conversation(conversation)
                .actionType(actionType)
                .status(PendingActionStatus.COLLECTING)
                .summary(truncate(summary, 900))
                .payloadJson(writePayload(payload))
                .expiresAt(nextExpiry())
                .build();
        pendingActionRepository.save(action);
        return action;
    }

    private AssistantReply pendingReply(PendingAction action, String content) {
        return new AssistantReply(content, ChatOutcome.CONFIRMATION,
                meta(action.getActionType(), action.getId(), PendingActionStatus.PENDING_CONFIRMATION));
    }

    private AssistantReply askingReply(PendingAction action, String content) {
        return new AssistantReply(content, ChatOutcome.CLARIFICATION,
                meta(action.getActionType(), action.getId(), PendingActionStatus.COLLECTING));
    }

    private AssistantReply cancelledReply(PendingAction action) {
        Map<String, Object> meta = meta(action.getActionType(), action.getId(), PendingActionStatus.CANCELLED);
        return new AssistantReply("Cancelled — nothing was changed.", ChatOutcome.CANCELLED, meta);
    }

    private boolean isTaskSwitch(IntentType intent) {
        return intent == IntentType.LIST_STUDENTS
                || intent == IntentType.LIST_WITHDRAWN_STUDENTS
                || intent == IntentType.FIND_STUDENT
                || intent == IntentType.COUNT_STUDENTS
                || intent == IntentType.LIST_BRANCHES
                || intent == IntentType.ADD_STUDENT
                || intent == IntentType.UPDATE_STUDENT
                || intent == IntentType.WITHDRAW_STUDENT
                || intent == IntentType.RESTORE_STUDENT
                || intent == IntentType.TRANSFER_STUDENT
                || intent == IntentType.TRANSFER_STUDENTS_BULK
                || intent == IntentType.CREATE_BRANCH
                || intent == IntentType.UPDATE_BRANCH_ADDRESS
                || intent == IntentType.ARCHIVE_BRANCH
                || intent == IntentType.RESTORE_BRANCH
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
        Branch mentioned = activeBranches(teacher).stream()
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

    private List<Branch> activeBranches(Teacher teacher) {
        return branchRepository.findByTeacherIdAndStatusOrderByNameAsc(
                teacher.getId(), BranchStatus.ACTIVE);
    }

    private Branch matchBranch(List<Branch> branches, String query) {
        String needle = normalizeForMatch(query);
        if (needle == null) {
            return null;
        }
        List<Branch> exact = branches.stream()
                .filter(branch -> namesMatch(branch, needle, true))
                .toList();
        if (exact.size() == 1) {
            return exact.get(0);
        }
        if (exact.size() > 1) {
            return null;
        }
        List<Branch> partial = branches.stream()
                .filter(branch -> namesMatch(branch, needle, false))
                .toList();
        return partial.size() == 1 ? partial.get(0) : null;
    }

    private boolean namesMatch(Branch branch, String needle, boolean exact) {
        String name = normalizeForMatch(branch.getName());
        String code = normalizeForMatch(branch.getBranchCode());
        if (exact) {
            return needle.equals(name) || needle.equals(code);
        }
        return (name != null && name.contains(needle)) || (code != null && code.contains(needle));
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
        if (branches.isEmpty()) {
            return "no active branches";
        }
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

    private String greetingText() {
        return "Hi! I can add, find, update, withdraw, restore and transfer students, manage your branches, "
                + "and answer questions about your academy. What would you like to do?";
    }

    private String helpText() {
        return "I can manage students and branches. Try: \"Add a student named Ananya with contact number "
                + "9876543210\", \"Withdraw Rahul\", \"Restore Rahul\", \"Move Rahul from Hyderabad to Bengaluru\", "
                + "\"Transfer all eligible students from Chennai to Hyderabad\", \"Add a new branch in Bengaluru\", "
                + "\"Archive my Chennai branch\", or \"How many active students are in my Bengaluru branch?\". "
                + "For attendance, fees and schedules, use the dashboard.";
    }
}
