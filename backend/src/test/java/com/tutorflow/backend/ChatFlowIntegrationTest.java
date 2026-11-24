package com.tutorflow.backend;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ChatFlowIntegrationTest extends IntegrationTestSupport {

    @Test
    void addStudentCollectsDetailsConfirmsAndSharesDashboardData() throws Exception {
        String token = register(uniqueEmail("chat-add"));
        long conversationId = createConversation(token);

        JsonNode first = send(token, conversationId, "Add a new student named Ananya", null);
        assertEquals("CLARIFICATION", first.path("outcome").asText());
        assertTrue(first.path("assistantMessage").path("content").asText()
                .contains("What is Ananya's contact number?"));

        mockMvc.perform(get("/api/v1/students")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(jsonPath("$.length()").value(0));

        JsonNode second = send(token, conversationId, "9876543210", null);
        assertEquals("CONFIRMATION", second.path("outcome").asText());
        assertTrue(second.path("assistantMessage").path("content").asText()
                .contains("Would you like me to add this student?"));

        mockMvc.perform(get("/api/v1/students")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(jsonPath("$.length()").value(0));

        JsonNode confirmed = send(token, conversationId, "Yes, add her", null);
        assertEquals("COMPLETED", confirmed.path("outcome").asText());
        assertTrue(confirmed.path("assistantMessage").path("content").asText()
                .contains("Ananya has been added successfully"));

        mockMvc.perform(get("/api/v1/students")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].fullName").value("Ananya"))
                .andExpect(jsonPath("$[0].contactNumber").value("9876543210"));

        JsonNode listed = send(token, conversationId, "Show my students", null);
        assertEquals("INFO", listed.path("outcome").asText());
        assertTrue(listed.path("assistantMessage").path("content").asText().contains("Ananya"));

        JsonNode counted = send(token, conversationId, "How many students do I have?", null);
        assertEquals("INFO", counted.path("outcome").asText());
        assertTrue(counted.path("assistantMessage").path("content").asText().contains("1 student"));

        JsonNode repeatedYes = send(token, conversationId, "yes", null);
        assertEquals("INFO", repeatedYes.path("outcome").asText());
        assertEquals("There is no pending action to confirm right now.",
                repeatedYes.path("assistantMessage").path("content").asText());

        mockMvc.perform(get("/api/v1/chat/conversations/{id}/messages", conversationId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(12));
    }

    @Test
    void cancelDiscardsPendingStudentWithoutWriting() throws Exception {
        String token = register(uniqueEmail("chat-cancel"));
        long conversationId = createConversation(token);

        JsonNode confirmation = send(token, conversationId,
                "Add student Rahul Verma with contact number 9876500000", null);
        assertEquals("CONFIRMATION", confirmation.path("outcome").asText());

        JsonNode cancelled = send(token, conversationId, "no", null);
        assertEquals("CANCELLED", cancelled.path("outcome").asText());
        assertEquals("Cancelled — nothing was changed.",
                cancelled.path("assistantMessage").path("content").asText());

        mockMvc.perform(get("/api/v1/students")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void replayedClientMessageIdReturnsTheSameAssistantReply() throws Exception {
        String token = register(uniqueEmail("chat-idempotent"));
        long conversationId = createConversation(token);

        JsonNode first = send(token, conversationId, "Show my students", "client-msg-1");
        JsonNode replay = send(token, conversationId, "Show my students", "client-msg-1");

        assertEquals(first.path("assistantMessage").path("id").asLong(),
                replay.path("assistantMessage").path("id").asLong());
        assertEquals(first.path("userMessage").path("id").asLong(),
                replay.path("userMessage").path("id").asLong());

        mockMvc.perform(get("/api/v1/chat/conversations/{id}/messages", conversationId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    void chatStatusReportsTheBuiltInRulesProvider() throws Exception {
        String token = register(uniqueEmail("chat-status"));
        mockMvc.perform(get("/api/v1/chat/status")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.provider").value("rules"))
                .andExpect(jsonPath("$.available").value(true));
    }

    private long createConversation(String token) throws Exception {
        var result = mockMvc.perform(post("/api/v1/chat/conversations")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andReturn();
        return json(result).path("id").asLong();
    }

    private JsonNode send(String token, long conversationId, String content, String clientMessageId)
            throws Exception {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("content", content);
        if (clientMessageId != null) {
            payload.put("clientMessageId", clientMessageId);
        }
        var result = mockMvc.perform(post("/api/v1/chat/conversations/{id}/messages", conversationId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(payload)))
                .andExpect(status().isOk())
                .andReturn();
        return json(result);
    }
}
