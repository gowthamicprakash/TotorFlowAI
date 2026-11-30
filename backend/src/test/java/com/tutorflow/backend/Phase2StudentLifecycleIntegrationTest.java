package com.tutorflow.backend;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class Phase2StudentLifecycleIntegrationTest extends IntegrationTestSupport {

    @Test
    void withdrawAndRestoreStudentLifecycle() throws Exception {
        String token = register(uniqueEmail("p2-lifecycle"));
        long branchId = mainBranchId(token);
        long studentId = addStudent(token, branchId, "Ananya Rao", "9876543210");

        JsonNode withdrawn = patchJson(token, "/api/v1/students/" + studentId + "/withdraw",
                Map.of("withdrawalDate", "2026-11-01", "reason", "Relocated to another city"));
        assertEquals("WITHDRAWN", withdrawn.path("status").asText());
        assertEquals(false, withdrawn.path("active").asBoolean());
        assertEquals("Relocated to another city", withdrawn.path("withdrawalReason").asText());
        assertTrue(withdrawn.path("withdrawnAt").asText().startsWith("2026-11-01"));

        mockMvc.perform(get("/api/v1/students")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(jsonPath("$.length()").value(0));
        mockMvc.perform(get("/api/v1/students?status=ALL")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(jsonPath("$.length()").value(1));
        mockMvc.perform(get("/api/v1/students/withdrawn")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].fullName").value("Ananya Rao"));

        JsonNode repeated = patchJson(token, "/api/v1/students/" + studentId + "/withdraw");
        assertEquals("WITHDRAWN", repeated.path("status").asText());

        JsonNode restored = patchJson(token, "/api/v1/students/" + studentId + "/restore");
        assertEquals("ACTIVE", restored.path("status").asText());
        assertEquals(true, restored.path("active").asBoolean());
        assertTrue(restored.path("withdrawnAt").isNull());
        assertTrue(restored.path("withdrawalReason").isNull());

        mockMvc.perform(get("/api/v1/students")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].status").value("ACTIVE"));
    }

    @Test
    void rejectsInvalidContactsDuplicatesAndArchivedBranches() throws Exception {
        String token = register(uniqueEmail("p2-validation"));
        long mainId = mainBranchId(token);

        addStudent(token, mainId, "Rahul Verma", "9876500000");

        mockMvc.perform(post("/api/v1/students")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "branchId", mainId,
                                "fullName", "Rahul Verma",
                                "contactNumber", "98765-00000"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("already exists")));

        addStudent(token, mainId, "Rahul Verma", "9876500001");
        addStudent(token, mainId, "Rohit Verma", "9876500000");

        mockMvc.perform(post("/api/v1/students")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "branchId", mainId,
                                "fullName", "Too Short",
                                "contactNumber", "12345"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("between 7 and 15 digits")));

        long puneId = createBranch(token, "Pune Campus", "Pune");
        patchJson(token, "/api/v1/branches/" + puneId + "/archive");
        mockMvc.perform(post("/api/v1/students")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "branchId", puneId,
                                "fullName", "Nikhil Rao",
                                "contactNumber", "9876500002"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("archived")));
    }

    @Test
    void transferMovesStudentRecordsHistoryAndRejectsArchivedTarget() throws Exception {
        String token = register(uniqueEmail("p2-transfer"));
        long mainId = mainBranchId(token);
        long northId = createBranch(token, "North Campus", "Bengaluru");
        long studentId = addStudent(token, mainId, "Rahul Verma", "9876500000");

        JsonNode transferred = patchJson(token, "/api/v1/students/" + studentId + "/transfer",
                Map.of("destinationBranchId", northId, "reason", "Family relocated"));
        assertEquals(northId, transferred.path("branchId").asLong());
        assertEquals("North Campus", transferred.path("branchName").asText());
        assertTrue(transferred.path("batchId").isNull());

        mockMvc.perform(get("/api/v1/students/{id}/transfers", studentId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].previousBranchId").value((int) mainId))
                .andExpect(jsonPath("$[0].newBranchId").value((int) northId))
                .andExpect(jsonPath("$[0].newBranchName").value("North Campus"))
                .andExpect(jsonPath("$[0].reason").value("Family relocated"))
                .andExpect(jsonPath("$[0].performedBy").value("Test Teacher"));

        long closedId = createBranch(token, "Closed Campus", "Chennai");
        patchJson(token, "/api/v1/branches/" + closedId + "/archive");
        mockMvc.perform(patch("/api/v1/students/{id}/transfer", studentId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                Map.of("destinationBranchId", closedId))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("archived")));

        String otherToken = register(uniqueEmail("p2-transfer-other"));
        mockMvc.perform(patch("/api/v1/students/{id}/transfer", studentId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(otherToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                Map.of("destinationBranchId", mainBranchId(otherToken)))))
                .andExpect(status().isNotFound());
    }

    @Test
    void bulkTransferMovesActiveStudentsAndSkipsWithdrawn() throws Exception {
        String token = register(uniqueEmail("p2-bulk"));
        long mainId = mainBranchId(token);
        long northId = createBranch(token, "North Campus", "Bengaluru");

        addStudent(token, mainId, "Aarav Sharma", "9876500001");
        addStudent(token, mainId, "Diya Patel", "9876500002");
        long withdrawnId = addStudent(token, mainId, "Kabir Singh", "9876500003");
        patchJson(token, "/api/v1/students/" + withdrawnId + "/withdraw");

        JsonNode result = postJson(token, "/api/v1/students/transfer-bulk",
                Map.of("fromBranchId", mainId, "toBranchId", northId, "reason", "Campus consolidation"));
        assertEquals(2, result.path("transferredCount").asInt());
        assertEquals(1, result.path("skippedCount").asInt());
        assertEquals(2, result.path("transferredStudents").size());

        mockMvc.perform(get("/api/v1/students?branchId=" + northId + "&status=ALL")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(jsonPath("$.length()").value(2));
        mockMvc.perform(get("/api/v1/students?branchId=" + mainId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(jsonPath("$.length()").value(0));
        mockMvc.perform(get("/api/v1/students?branchId=" + mainId + "&status=ALL")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].status").value("WITHDRAWN"));

        mockMvc.perform(post("/api/v1/students/transfer-bulk")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                Map.of("fromBranchId", northId, "toBranchId", northId))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("must be different")));
    }

    @Test
    void searchFilterAndPagination() throws Exception {
        String token = register(uniqueEmail("p2-search"));
        long mainId = mainBranchId(token);

        addStudent(token, mainId, "Aarav Sharma", "9876500001");
        addStudent(token, mainId, "Diya Patel", "9876500002");
        addStudent(token, mainId, "Kabir Singh", "9876500003");

        mockMvc.perform(get("/api/v1/students?search=Aarav")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].fullName").value("Aarav Sharma"));
        mockMvc.perform(get("/api/v1/students?search=9876500002")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].fullName").value("Diya Patel"));
        mockMvc.perform(get("/api/v1/students?status=WITHDRAWN")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(jsonPath("$.length()").value(0));
        mockMvc.perform(get("/api/v1/students?status=FOO")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("Unknown student status")));

        mockMvc.perform(get("/api/v1/students/page?page=0&size=2")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(2))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(2))
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.totalPages").value(2));

        mockMvc.perform(get("/api/v1/students/page?page=1&size=2")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.page").value(1));

        mockMvc.perform(get("/api/v1/students/page?search=patel&size=5")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].fullName").value("Diya Patel"));
    }

    @Test
    void restoreRequiresAnActiveBranchWhenOriginalIsArchived() throws Exception {
        String token = register(uniqueEmail("p2-restore-branch"));
        long mainId = mainBranchId(token);
        long satelliteId = createBranch(token, "Satellite Campus", "Chennai");
        long studentId = addStudent(token, satelliteId, "Meera Nair", "9876500000");

        patchJson(token, "/api/v1/students/" + studentId + "/withdraw");
        patchJson(token, "/api/v1/branches/" + satelliteId + "/archive");

        mockMvc.perform(patch("/api/v1/students/{id}/restore", studentId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("original branch is archived")));

        JsonNode restored = patchJson(token, "/api/v1/students/" + studentId + "/restore",
                Map.of("branchId", mainId));
        assertEquals("ACTIVE", restored.path("status").asText());
        assertEquals(mainId, restored.path("branchId").asLong());

        mockMvc.perform(get("/api/v1/students/{id}/transfers", studentId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].previousBranchId").value((int) satelliteId))
                .andExpect(jsonPath("$[0].newBranchId").value((int) mainId))
                .andExpect(jsonPath("$[0].reason").value("Restored to a different branch"));
    }

    @Test
    void updateStudentSupportsProfileFieldsAndStatusTransitions() throws Exception {
        String token = register(uniqueEmail("p2-update"));
        long mainId = mainBranchId(token);
        long studentId = addStudent(token, mainId, "Ishaan Gupta", "9876500000");

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("branchId", mainId);
        payload.put("fullName", "Ishaan Gupta");
        payload.put("contactNumber", "9876500000");
        payload.put("email", "ishaan@example.com");
        payload.put("gender", "Male");
        payload.put("address", "14 Lake Road");
        payload.put("status", "WITHDRAWN");
        payload.put("withdrawalReason", "Completed the course");

        JsonNode updated = putJson(token, "/api/v1/students/" + studentId, payload);
        assertEquals("WITHDRAWN", updated.path("status").asText());
        assertEquals("ishaan@example.com", updated.path("email").asText());
        assertEquals("14 Lake Road", updated.path("address").asText());

        payload.put("status", "ACTIVE");
        JsonNode reactivated = putJson(token, "/api/v1/students/" + studentId, payload);
        assertEquals("ACTIVE", reactivated.path("status").asText());
        assertEquals(true, reactivated.path("active").asBoolean());
    }
}
