package com.tutorflow.backend;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

class Phase2AiAssistantIntegrationTest extends IntegrationTestSupport {

    @Test
    void addsStudentAndAnswersQuestionsThroughChat() throws Exception {
        String token = register(uniqueEmail("p2-ai-add"));
        long conversationId = openConversation(token);

        JsonNode confirmation = sendChat(token, conversationId,
                "Add a student named Ananya with contact number 9876543210");
        assertEquals("CONFIRMATION", confirmation.path("outcome").asText());
        assertTrue(confirmation.path("assistantMessage").path("content").asText()
                .contains("Would you like me to add this student?"));

        JsonNode completed = sendChat(token, conversationId, "Yes, add her");
        assertEquals("COMPLETED", completed.path("outcome").asText());
        assertTrue(completed.path("assistantMessage").path("content").asText()
                .contains("Ananya has been added successfully"));

        JsonNode listed = sendChat(token, conversationId, "Show my students");
        assertEquals("INFO", listed.path("outcome").asText());
        assertTrue(listed.path("assistantMessage").path("content").asText().contains("Ananya"));

        JsonNode counted = sendChat(token, conversationId, "How many students do I have?");
        assertEquals("INFO", counted.path("outcome").asText());
        assertTrue(counted.path("assistantMessage").path("content").asText().contains("1 student"));

        mockMvc.perform(get("/api/v1/students")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].fullName").value("Ananya"))
                .andExpect(jsonPath("$[0].status").value("ACTIVE"));
    }

    @Test
    void createsBranchListsBranchesAndCountsStudentsInBranch() throws Exception {
        String token = register(uniqueEmail("p2-ai-branch"));
        long conversationId = openConversation(token);

        JsonNode created = sendChat(token, conversationId, "Add a new branch in Bengaluru");
        assertEquals("COMPLETED", created.path("outcome").asText());
        assertTrue(created.path("assistantMessage").path("content").asText()
                .contains("Branch Bengaluru created with code BENGALURU"));

        mockMvc.perform(get("/api/v1/branches")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(jsonPath("$.length()").value(2));

        JsonNode listed = sendChat(token, conversationId, "Show my branches");
        assertEquals("INFO", listed.path("outcome").asText());
        String listContent = listed.path("assistantMessage").path("content").asText();
        assertTrue(listContent.contains("Bengaluru (BENGALURU, 0 active students)"));
        assertTrue(listContent.contains("Main Branch (MAIN, 0 active students)"));

        long bengaluruId = 0;
        for (JsonNode branch : getJson(token, "/api/v1/branches")) {
            if ("Bengaluru".equals(branch.path("name").asText())) {
                bengaluruId = branch.path("id").asLong();
            }
        }
        addStudent(token, bengaluruId, "Ananya Rao", "9876543210");

        JsonNode counted = sendChat(token, conversationId,
                "How many active students are in my Bengaluru branch?");
        assertEquals("INFO", counted.path("outcome").asText());
        assertTrue(counted.path("assistantMessage").path("content").asText()
                .contains("You have 1 active student in Bengaluru."));
    }

    @Test
    void withdrawCancelAndRestoreThroughChat() throws Exception {
        String token = register(uniqueEmail("p2-ai-withdraw"));
        long branchId = mainBranchId(token);
        long studentId = addStudent(token, branchId, "Rahul Verma", "9876500000");
        long conversationId = openConversation(token);

        JsonNode confirmation = sendChat(token, conversationId, "Withdraw Rahul");
        assertEquals("CONFIRMATION", confirmation.path("outcome").asText());
        assertTrue(confirmation.path("assistantMessage").path("content").asText()
                .contains("I'll mark Rahul Verma"));

        JsonNode cancelled = sendChat(token, conversationId, "no");
        assertEquals("CANCELLED", cancelled.path("outcome").asText());
        assertEquals("Cancelled — nothing was changed.",
                cancelled.path("assistantMessage").path("content").asText());

        mockMvc.perform(get("/api/v1/students/{id}", studentId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(jsonPath("$.status").value("ACTIVE"));

        sendChat(token, conversationId, "Withdraw Rahul");
        JsonNode withdrawn = sendChat(token, conversationId, "yes");
        assertEquals("COMPLETED", withdrawn.path("outcome").asText());
        assertTrue(withdrawn.path("assistantMessage").path("content").asText()
                .contains("has been withdrawn and removed from active operations"));

        JsonNode listed = sendChat(token, conversationId, "Show withdrawn students");
        assertEquals("INFO", listed.path("outcome").asText());
        assertTrue(listed.path("assistantMessage").path("content").asText()
                .contains("You have 1 withdrawn student: Rahul Verma."));

        JsonNode restoreConfirmation = sendChat(token, conversationId, "Restore Rahul");
        assertEquals("CONFIRMATION", restoreConfirmation.path("outcome").asText());
        assertTrue(restoreConfirmation.path("assistantMessage").path("content").asText()
                .contains("I'll restore Rahul Verma"));

        JsonNode restored = sendChat(token, conversationId, "yes");
        assertEquals("COMPLETED", restored.path("outcome").asText());
        assertTrue(restored.path("assistantMessage").path("content").asText()
                .contains("is active again in Main Branch."));

        mockMvc.perform(get("/api/v1/students/{id}", studentId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(jsonPath("$.status").value("ACTIVE"));
    }

    @Test
    void transfersStudentThroughChatAfterConfirmation() throws Exception {
        String token = register(uniqueEmail("p2-ai-transfer"));
        long chennaiId = createBranch(token, "Chennai", "Chennai");
        long bengaluruId = createBranch(token, "Bengaluru", "Bengaluru");
        long studentId = addStudent(token, chennaiId, "Rahul Verma", "9876500000");
        long conversationId = openConversation(token);

        JsonNode confirmation = sendChat(token, conversationId,
                "Move Rahul from Chennai to Bengaluru");
        assertEquals("CONFIRMATION", confirmation.path("outcome").asText());
        assertTrue(confirmation.path("assistantMessage").path("content").asText()
                .contains("I'll move Rahul Verma from Chennai to Bengaluru"));

        JsonNode completed = sendChat(token, conversationId, "yes");
        assertEquals("COMPLETED", completed.path("outcome").asText());
        assertTrue(completed.path("assistantMessage").path("content").asText()
                .contains("has been moved from Chennai to Bengaluru"));
        assertTrue(completed.path("assistantMessage").path("content").asText()
                .contains("recorded in the student's history"));

        mockMvc.perform(get("/api/v1/students/{id}", studentId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(jsonPath("$.branchId").value((int) bengaluruId));
        mockMvc.perform(get("/api/v1/students/{id}/transfers", studentId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].previousBranchName").value("Chennai"))
                .andExpect(jsonPath("$[0].newBranchName").value("Bengaluru"));
    }

    @Test
    void bulkTransferThroughChatSkipsWithdrawnStudents() throws Exception {
        String token = register(uniqueEmail("p2-ai-bulk"));
        long chennaiId = createBranch(token, "Chennai", "Chennai");
        long bengaluruId = createBranch(token, "Bengaluru", "Bengaluru");
        addStudent(token, chennaiId, "Aarav Sharma", "9876500001");
        addStudent(token, chennaiId, "Diya Patel", "9876500002");
        long withdrawnId = addStudent(token, chennaiId, "Kabir Singh", "9876500003");
        patchJson(token, "/api/v1/students/" + withdrawnId + "/withdraw");
        long conversationId = openConversation(token);

        JsonNode confirmation = sendChat(token, conversationId,
                "Transfer all eligible students from Chennai to Bengaluru");
        assertEquals("CONFIRMATION", confirmation.path("outcome").asText());
        String summary = confirmation.path("assistantMessage").path("content").asText();
        assertTrue(summary.contains("I'll transfer 2 active students from Chennai to Bengaluru"));
        assertTrue(summary.contains("Withdrawn students stay unchanged"));

        JsonNode completed = sendChat(token, conversationId, "yes");
        assertEquals("COMPLETED", completed.path("outcome").asText());
        assertTrue(completed.path("assistantMessage").path("content").asText()
                .contains("Moved 2 active students from Chennai to Bengaluru"));

        mockMvc.perform(get("/api/v1/students?branchId=" + bengaluruId + "&status=ALL")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(jsonPath("$.length()").value(2));
        mockMvc.perform(get("/api/v1/students?branchId=" + chennaiId + "&status=ALL")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].status").value("WITHDRAWN"));
    }

    @Test
    void archivesAndRestoresBranchThroughChat() throws Exception {
        String token = register(uniqueEmail("p2-ai-archive"));
        createBranch(token, "Pune", "Pune");
        long conversationId = openConversation(token);

        JsonNode confirmation = sendChat(token, conversationId, "Archive my Pune branch");
        assertEquals("CONFIRMATION", confirmation.path("outcome").asText());
        assertTrue(confirmation.path("assistantMessage").path("content").asText()
                .contains("I'll archive branch Pune"));

        JsonNode archived = sendChat(token, conversationId, "yes");
        assertEquals("COMPLETED", archived.path("outcome").asText());
        assertTrue(archived.path("assistantMessage").path("content").asText()
                .contains("Branch Pune has been archived"));

        mockMvc.perform(get("/api/v1/branches")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(jsonPath("$.length()").value(1));

        JsonNode restoreConfirmation = sendChat(token, conversationId, "Restore my Pune branch");
        assertEquals("CONFIRMATION", restoreConfirmation.path("outcome").asText());
        assertTrue(restoreConfirmation.path("assistantMessage").path("content").asText()
                .contains("I'll restore branch Pune"));

        JsonNode restored = sendChat(token, conversationId, "yes");
        assertEquals("COMPLETED", restored.path("outcome").asText());
        assertTrue(restored.path("assistantMessage").path("content").asText()
                .contains("is active again and can accept students"));

        mockMvc.perform(get("/api/v1/branches")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    void archiveWithoutBranchNameAsksForClarification() throws Exception {
        String token = register(uniqueEmail("p2-ai-archive-null"));
        createBranch(token, "Pune", "Pune");
        long conversationId = openConversation(token);

        JsonNode clarification = sendChat(token, conversationId, "Archive the branch");
        assertEquals("CLARIFICATION", clarification.path("outcome").asText());
        assertEquals("Which branch should I archive?",
                clarification.path("assistantMessage").path("content").asText());

        JsonNode confirmation = sendChat(token, conversationId, "Archive my Pune branch");
        assertEquals("CONFIRMATION", confirmation.path("outcome").asText());
        assertTrue(confirmation.path("assistantMessage").path("content").asText()
                .contains("I'll archive branch Pune"));
    }

    @Test
    void archiveIsBlockedWhileBranchHasActiveStudents() throws Exception {
        String token = register(uniqueEmail("p2-ai-archive-blocked"));
        long chennaiId = createBranch(token, "Chennai", "Chennai");
        addStudent(token, chennaiId, "Rahul Verma", "9876500000");
        long conversationId = openConversation(token);

        JsonNode blocked = sendChat(token, conversationId, "Archive my Chennai branch");
        assertEquals("FAILED", blocked.path("outcome").asText());
        assertTrue(blocked.path("assistantMessage").path("content").asText()
                .contains("still has 1 active student"));

        JsonNode followUp = sendChat(token, conversationId, "yes");
        assertEquals("INFO", followUp.path("outcome").asText());
        assertEquals("There is no pending action to confirm right now.",
                followUp.path("assistantMessage").path("content").asText());
    }

    @Test
    void updatesStudentPhoneThroughChat() throws Exception {
        String token = register(uniqueEmail("p2-ai-phone"));
        long branchId = mainBranchId(token);
        long studentId = addStudent(token, branchId, "Rahul Verma", "9876500000");
        long conversationId = openConversation(token);

        JsonNode updated = sendChat(token, conversationId,
                "Update Rahul's phone number to 9876500099");
        assertEquals("COMPLETED", updated.path("outcome").asText());
        assertTrue(updated.path("assistantMessage").path("content").asText()
                .contains("Rahul Verma's phone number is now 9876500099."));

        mockMvc.perform(get("/api/v1/students/{id}", studentId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(jsonPath("$.contactNumber").value("9876500099"));
    }

    @Test
    void ambiguousStudentNamesAskForClarificationInsteadOfActing() throws Exception {
        String token = register(uniqueEmail("p2-ai-ambiguous"));
        long mainId = mainBranchId(token);
        long bengaluruId = createBranch(token, "Bengaluru", "Bengaluru");
        addStudent(token, mainId, "Ananya Rao", "9876543210");
        addStudent(token, bengaluruId, "Ananya Rao", "9876543211");
        long conversationId = openConversation(token);

        JsonNode ambiguous = sendChat(token, conversationId, "Withdraw Ananya");
        assertEquals("CLARIFICATION", ambiguous.path("outcome").asText());
        String content = ambiguous.path("assistantMessage").path("content").asText();
        assertTrue(content.contains("I found 2 students matching"));
        assertTrue(content.contains("Please use the full name"));

        JsonNode followUp = sendChat(token, conversationId, "yes");
        assertEquals("INFO", followUp.path("outcome").asText());

        mockMvc.perform(get("/api/v1/students?status=ALL")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].status").value("ACTIVE"))
                .andExpect(jsonPath("$[1].status").value("ACTIVE"));
    }

    @Test
    void assistantNeverReachesAnotherAcademy() throws Exception {
        String ownerToken = register(uniqueEmail("p2-ai-owner"));
        long ownerBranchId = mainBranchId(ownerToken);
        addStudent(ownerToken, ownerBranchId, "Ananya Rao", "9876543210");

        String otherToken = register(uniqueEmail("p2-ai-other"));
        long conversationId = openConversation(otherToken);

        JsonNode result = sendChat(otherToken, conversationId, "Withdraw Ananya");
        assertEquals("INFO", result.path("outcome").asText());
        assertTrue(result.path("assistantMessage").path("content").asText()
                .contains("I couldn't find an active student named"));

        JsonNode listed = sendChat(otherToken, conversationId, "Show my students");
        assertEquals("INFO", listed.path("outcome").asText());
        assertTrue(listed.path("assistantMessage").path("content").asText()
                .contains("You don't have any active students yet"));

        mockMvc.perform(get("/api/v1/students")
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownerToken)))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].status").value("ACTIVE"));
    }
}
