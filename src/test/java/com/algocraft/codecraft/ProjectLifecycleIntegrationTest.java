package com.algocraft.codecraft;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * End-to-end Milestone 1 flow against a real PostgreSQL. Skipped automatically when Docker is
 * unavailable.
 */
@Testcontainers(disabledWithoutDocker = true)
@Import(TestcontainersConfiguration.class)
@SpringBootTest(properties = "codecraft.workspace-path=target/test-workspace")
@AutoConfigureMockMvc
class ProjectLifecycleIntegrationTest {

  private static final String SEEDED_CHANNEL = "3f1c2a9e-6b1d-4c8e-9a51-7d2f0e4b8c11";

  @Autowired MockMvc mvc;

  private static String extract(MvcResult result, String field) throws Exception {
    Matcher m =
        Pattern.compile("\"" + field + "\"\\s*:\\s*\"([^\"]+)\"")
            .matcher(result.getResponse().getContentAsString());
    if (!m.find()) {
      throw new AssertionError("Field " + field + " not in response");
    }
    return m.group(1);
  }

  @Test
  void createListUpdateAndDeleteProject() throws Exception {
    mvc.perform(get("/api/v1/channels/" + SEEDED_CHANNEL))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.name").value("Algo Craft by Aniket"));

    MvcResult created =
        mvc.perform(
                post("/api/v1/projects")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        """
                        {"channelId":"%s","title":"How Java HashMap Works Internally"}
                        """
                            .formatted(SEEDED_CHANNEL)))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.status").value("DRAFT"))
            .andExpect(jsonPath("$.videoFormat").value("LONG_FORM"))
            .andExpect(jsonPath("$.language").value("en"))
            .andExpect(jsonPath("$.targetDurationSeconds").value(540))
            .andReturn();
    String id = extract(created, "id");

    mvc.perform(get("/api/v1/projects").param("status", "DRAFT"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.totalElements").value(1))
        .andExpect(jsonPath("$.content[0].id").value(id));

    String update =
        """
        {"title":"How Java HashMap Works Internally (Deep Dive)","videoFormat":"LONG_FORM",
         "targetDurationSeconds":600,"language":"en","audienceLevel":"JUNIOR",
         "visualStyle":"ANIMATED_EXPLAINER","version":%d}
        """;
    mvc.perform(
            put("/api/v1/projects/" + id)
                .contentType(MediaType.APPLICATION_JSON)
                .content(update.formatted(0)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.version").value(1))
        .andExpect(jsonPath("$.audienceLevel").value("JUNIOR"));

    // Stale version is rejected
    mvc.perform(
            put("/api/v1/projects/" + id)
                .contentType(MediaType.APPLICATION_JSON)
                .content(update.formatted(0)))
        .andExpect(status().isConflict());

    mvc.perform(get("/api/v1/dashboard"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.totalProjects").value(1))
        .andExpect(jsonPath("$.drafts").value(1))
        .andExpect(jsonPath("$.recentProjects[0].id").value(id));

    mvc.perform(delete("/api/v1/projects/" + id)).andExpect(status().isNoContent());
    mvc.perform(get("/api/v1/projects/" + id)).andExpect(status().isNotFound());
  }
}
