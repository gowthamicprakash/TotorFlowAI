package com.tutorflow.backend;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class TenantIsolationIntegrationTest extends IntegrationTestSupport {

    @Test
    void studentsAreScopedToTheOwningTeacher() throws Exception {
        String tokenA = register(uniqueEmail("tenant-a"));
        String tokenB = register(uniqueEmail("tenant-b"));

        long branchIdA = firstBranchId(tokenA);
        long studentId = createStudent(tokenA, branchIdA, "Ananya", "9876543210");

        mockMvc.perform(get("/api/v1/students")
                        .header(HttpHeaders.AUTHORIZATION, bearer(tokenA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].fullName").value("Ananya"));

        mockMvc.perform(get("/api/v1/students")
                        .header(HttpHeaders.AUTHORIZATION, bearer(tokenB)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));

        mockMvc.perform(get("/api/v1/students/{id}", studentId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(tokenB)))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/api/v1/students")
                        .param("branchId", String.valueOf(branchIdA))
                        .header(HttpHeaders.AUTHORIZATION, bearer(tokenB)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));

        mockMvc.perform(post("/api/v1/students")
                        .header(HttpHeaders.AUTHORIZATION, bearer(tokenB))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "branchId", branchIdA,
                                "fullName", "Intruder",
                                "contactNumber", "9000000000"
                        ))))
                .andExpect(status().isNotFound());
    }

    @Test
    void conversationsAreScopedToTheOwningTeacher() throws Exception {
        String tokenA = register(uniqueEmail("chat-a"));
        String tokenB = register(uniqueEmail("chat-b"));

        MvcResult created = mockMvc.perform(post("/api/v1/chat/conversations")
                        .header(HttpHeaders.AUTHORIZATION, bearer(tokenA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andReturn();
        long conversationId = json(created).path("id").asLong();

        mockMvc.perform(get("/api/v1/chat/conversations/{id}/messages", conversationId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(tokenB)))
                .andExpect(status().isNotFound());

        mockMvc.perform(post("/api/v1/chat/conversations/{id}/messages", conversationId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(tokenB))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("content", "Show my students"))))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/api/v1/chat/conversations")
                        .header(HttpHeaders.AUTHORIZATION, bearer(tokenB)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));

        mockMvc.perform(get("/api/v1/chat/conversations")
                        .header(HttpHeaders.AUTHORIZATION, bearer(tokenA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    void branchesAreScopedToTheOwningTeacher() throws Exception {
        String tokenA = register(uniqueEmail("branch-a"));
        String tokenB = register(uniqueEmail("branch-b"));

        long branchIdA = firstBranchId(tokenA);

        mockMvc.perform(get("/api/v1/branches/{id}", branchIdA)
                        .header(HttpHeaders.AUTHORIZATION, bearer(tokenB)))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/api/v1/branches")
                        .header(HttpHeaders.AUTHORIZATION, bearer(tokenB)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(org.hamcrest.Matchers.not((int) branchIdA)));
    }

    private long firstBranchId(String token) throws Exception {
        MvcResult result = mockMvc.perform(get("/api/v1/branches")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode branches = json(result);
        return branches.get(0).path("id").asLong();
    }

    private long createStudent(String token, long branchId, String fullName, String contactNumber) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/students")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "branchId", branchId,
                                "fullName", fullName,
                                "contactNumber", contactNumber
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        return json(result).path("id").asLong();
    }
}
