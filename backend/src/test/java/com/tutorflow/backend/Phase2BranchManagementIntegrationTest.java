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

class Phase2BranchManagementIntegrationTest extends IntegrationTestSupport {

    @Test
    void registrationProvisionMainBranchAndCodesAreGeneratedPerTeacher() throws Exception {
        String token = register(uniqueEmail("p2-branches"));

        JsonNode main = getJson(token, "/api/v1/branches");
        assertEquals(1, main.size());
        assertEquals("Main Branch", main.get(0).path("name").asText());
        assertEquals("MAIN", main.get(0).path("branchCode").asText());
        assertEquals("ACTIVE", main.get(0).path("status").asText());

        long chennai = createBranch(token, "Chennai", "Chennai");
        assertEquals("CHENNAI", getJson(token, "/api/v1/branches/" + chennai).path("branchCode").asText());

        long chennaiTwo = createBranch(token, "Chennai", "Chennai");
        assertEquals("CHENNAI-2", getJson(token, "/api/v1/branches/" + chennaiTwo).path("branchCode").asText());

        long custom = createBranch(token, "Kochi", "Kochi", "koch i");
        assertEquals("KOCH-I", getJson(token, "/api/v1/branches/" + custom).path("branchCode").asText());

        mockMvc.perform(post("/api/v1/branches")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "Duplicate Code",
                                "city", "Kochi",
                                "branchCode", "KOCH-I"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("already used")));

        mockMvc.perform(get("/api/v1/branches?search=koch")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].branchCode").value("KOCH-I"));
    }

    @Test
    void updateBranchChangesDetailsAndRejectsDuplicateCodes() throws Exception {
        String token = register(uniqueEmail("p2-branch-update"));
        long chennai = createBranch(token, "Chennai", "Chennai");
        long pune = createBranch(token, "Pune", "Pune", "PUNE");

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("name", "Chennai Central");
        payload.put("branchCode", "chennai central");
        payload.put("address", "12 Marina Road");
        payload.put("city", "Chennai");
        payload.put("state", "Tamil Nadu");
        payload.put("postalCode", "600001");
        payload.put("contactNumber", "9876500000");
        payload.put("email", "chennai@example.com");

        JsonNode updated = putJson(token, "/api/v1/branches/" + chennai, payload);
        assertEquals("Chennai Central", updated.path("name").asText());
        assertEquals("CHENNAI-CENTRAL", updated.path("branchCode").asText());
        assertEquals("12 Marina Road", updated.path("address").asText());
        assertEquals("Tamil Nadu", updated.path("state").asText());
        assertEquals("600001", updated.path("postalCode").asText());
        assertEquals("chennai@example.com", updated.path("email").asText());

        payload.put("branchCode", "PUNE");
        mockMvc.perform(put("/api/v1/branches/" + chennai)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(payload)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("already used")));

        payload.put("name", "");
        mockMvc.perform(put("/api/v1/branches/" + chennai)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(payload)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.name").exists());

        assertEquals("PUNE", getJson(token, "/api/v1/branches/" + pune).path("branchCode").asText());
    }

    @Test
    void archiveGuardsAndRestoreFlow() throws Exception {
        String token = register(uniqueEmail("p2-branch-archive"));
        long mainId = mainBranchId(token);
        long puneId = createBranch(token, "Pune Campus", "Pune");
        long studentId = addStudent(token, puneId, "Nikhil Rao", "9876500000");

        mockMvc.perform(patch("/api/v1/branches/{id}/archive", puneId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("still has 1 active student")));

        patchJson(token, "/api/v1/students/" + studentId + "/withdraw");
        JsonNode archived = patchJson(token, "/api/v1/branches/" + puneId + "/archive");
        assertEquals("ARCHIVED", archived.path("status").asText());

        mockMvc.perform(get("/api/v1/branches")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value((int) mainId));
        mockMvc.perform(get("/api/v1/branches?status=ALL")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(jsonPath("$.length()").value(2));
        mockMvc.perform(get("/api/v1/branches/{id}/students?status=ALL", puneId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].status").value("WITHDRAWN"));
        mockMvc.perform(get("/api/v1/branches/{id}/students", puneId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(jsonPath("$.length()").value(0));

        mockMvc.perform(patch("/api/v1/branches/{id}/archive", mainId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("at least one active branch")));

        JsonNode restored = patchJson(token, "/api/v1/branches/" + puneId + "/restore");
        assertEquals("ACTIVE", restored.path("status").asText());
        mockMvc.perform(get("/api/v1/branches")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    void branchCountsOnlyActiveStudents() throws Exception {
        String token = register(uniqueEmail("p2-branch-count"));
        long mainId = mainBranchId(token);
        long northId = createBranch(token, "North Campus", "Bengaluru");

        addStudent(token, mainId, "Aarav Sharma", "9876500001");
        addStudent(token, mainId, "Diya Patel", "9876500002");
        long withdrawnId = addStudent(token, mainId, "Kabir Singh", "9876500003");
        patchJson(token, "/api/v1/students/" + withdrawnId + "/withdraw");

        assertEquals(2, getJson(token, "/api/v1/branches/" + mainId).path("activeStudentCount").asInt());
        assertEquals(0, getJson(token, "/api/v1/branches/" + northId).path("activeStudentCount").asInt());

        JsonNode branches = getJson(token, "/api/v1/branches");
        for (JsonNode branch : branches) {
            if (branch.path("id").asLong() == mainId) {
                assertEquals(2, branch.path("activeStudentCount").asInt());
            }
        }
    }

    @Test
    void branchesAreIsolatedPerAcademy() throws Exception {
        String ownerToken = register(uniqueEmail("p2-branch-owner"));
        long ownerBranchId = mainBranchId(ownerToken);
        addStudent(ownerToken, ownerBranchId, "Ananya Rao", "9876543210");

        String otherToken = register(uniqueEmail("p2-branch-other"));

        mockMvc.perform(get("/api/v1/branches/{id}", ownerBranchId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(otherToken)))
                .andExpect(status().isNotFound());
        mockMvc.perform(patch("/api/v1/branches/{id}/archive", ownerBranchId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(otherToken)))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/branches/{id}/students?status=ALL", ownerBranchId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(otherToken)))
                .andExpect(status().isNotFound());

        JsonNode otherBranches = getJson(otherToken, "/api/v1/branches");
        assertEquals(1, otherBranches.size());
        assertTrue(otherBranches.get(0).path("id").asLong() != ownerBranchId);
        assertEquals("MAIN", otherBranches.get(0).path("branchCode").asText());
    }
}
