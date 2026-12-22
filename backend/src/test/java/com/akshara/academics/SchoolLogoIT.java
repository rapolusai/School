package com.akshara.academics;

import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import com.akshara.support.IntegrationTest;
import com.akshara.support.TestApi;
import com.akshara.support.TestApi.School;
import com.akshara.support.TestApi.Session;

class SchoolLogoIT extends IntegrationTest {

    /** A 1x1 PNG. */
    private static final byte[] PNG = java.util.Base64.getDecoder().decode(
            "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNkYPhfDwAChwGA60e6kgAAAABJRU5ErkJggg==");

    private ResultActions upload(Session session, String name, String type, byte[] bytes) throws Exception {
        return mvc.perform(MockMvcRequestBuilders.multipart("/api/school/profile/logo")
                .file(new MockMultipartFile("file", name, type, bytes))
                .header("Authorization", "Bearer " + session.accessToken()));
    }

    @Test
    void adminsUploadTheLogoAndEveryMemberSeesIt() throws Exception {
        School school = api.signup();
        Session admin = api.login(school);
        api.get("/api/school/profile/logo", admin.accessToken())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fileId").isEmpty());

        upload(admin, "notes.txt", "text/plain", "x".getBytes(StandardCharsets.UTF_8))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.file").exists());

        String first = TestApi.read(upload(admin, "logo.png", "image/png", PNG).andExpect(status().isOk()), "$.fileId");
        String second = TestApi.read(upload(admin, "logo2.png", "image/png", PNG).andExpect(status().isOk()),
                "$.fileId");
        api.get("/api/school/profile/logo", admin.accessToken()).andExpect(jsonPath("$.fileId").value(second));
        api.get("/api/files/" + first, admin.accessToken()).andExpect(status().isNotFound());

        String email = "teacher@" + school.code() + ".akshara.test";
        api.createUser(admin, "Teacher", email, List.of("TEACHER"));
        Session teacher = api.login(school.code(), email, TestApi.PASSWORD);
        api.get("/api/school/profile/logo", teacher.accessToken()).andExpect(jsonPath("$.fileId").value(second));
        api.get("/api/files/" + second, teacher.accessToken()).andExpect(status().isOk());
        upload(teacher, "logo.png", "image/png", PNG).andExpect(status().isForbidden());

        // Another school cannot download it.
        School other = api.signup();
        Session otherAdmin = api.login(other);
        api.get("/api/files/" + second, otherAdmin.accessToken()).andExpect(status().isNotFound());

        api.get("/api/audit-events?limit=50", admin.accessToken())
                .andExpect(jsonPath("$[*].action", hasItem("school.logo_updated")));

        mvc.perform(MockMvcRequestBuilders.delete("/api/school/profile/logo")
                .header("Authorization", "Bearer " + admin.accessToken()))
                .andExpect(status().isNoContent());
        api.get("/api/school/profile/logo", admin.accessToken()).andExpect(jsonPath("$.fileId").isEmpty());
    }
}
