package com.akshara.academics;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import com.akshara.support.IntegrationTest;
import com.akshara.support.TestApi;
import com.akshara.support.TestApi.School;
import com.akshara.support.TestApi.Session;

class SchoolLogoIT extends IntegrationTest {

    /** The PNG signature and an IHDR chunk start: enough for the upload check, which reads the magic bytes. */
    static final byte[] PNG = { (byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n', 0, 0, 0, 13, 'I', 'H', 'D', 'R',
            0, 0, 0, 1, 0, 0, 0, 1, 8, 6, 0, 0, 0 };

    private School school;
    private Session admin;

    @BeforeEach
    void school() throws Exception {
        school = api.signup();
        admin = api.login(school);
    }

    private ResultActions upload(Session session, MockMultipartFile file) throws Exception {
        return mvc.perform(MockMvcRequestBuilders.multipart("/api/school/profile/logo").file(file)
                .header("Authorization", "Bearer " + session.accessToken()));
    }

    private static MockMultipartFile png(String name) {
        return new MockMultipartFile("file", name, "image/png", PNG);
    }

    @Test
    void anAdminSetsTheLogoAndEveryoneInTheSchoolSeesIt() throws Exception {
        api.get("/api/me", admin.accessToken()).andExpect(jsonPath("$.tenant.logoFileId").isEmpty());

        String first = TestApi.read(upload(admin, png("crest.png")).andExpect(status().isOk()), "$.logoFileId");
        api.get("/api/school/profile", admin.accessToken()).andExpect(jsonPath("$.logoFileId").value(first));
        api.get("/api/me", admin.accessToken()).andExpect(jsonPath("$.tenant.logoFileId").value(first));

        String email = "parent@" + school.code() + ".akshara.test";
        api.createUser(admin, "A Parent", email, List.of("PARENT"));
        Session parent = api.login(school.code(), email, TestApi.PASSWORD);
        api.get("/api/files/" + first, parent.accessToken()).andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "image/png"));

        // Uploading again replaces it: the old file is gone.
        String second = TestApi.read(upload(admin, png("crest-2.png")).andExpect(status().isOk()), "$.logoFileId");
        api.get("/api/me", admin.accessToken()).andExpect(jsonPath("$.tenant.logoFileId").value(second))
                .andExpect(jsonPath("$.tenant.logoFileId").value(not(first)));
        api.get("/api/files/" + first, admin.accessToken()).andExpect(status().isNotFound());

        api.delete("/api/school/profile/logo", admin.accessToken()).andExpect(status().isOk())
                .andExpect(jsonPath("$.logoFileId").isEmpty());
        api.get("/api/files/" + second, admin.accessToken()).andExpect(status().isNotFound());
        api.get("/api/audit-events?limit=50", admin.accessToken())
                .andExpect(jsonPath("$[*].action", hasItem("school.logo_changed")))
                .andExpect(jsonPath("$[*].action", hasItem("school.logo_removed")));
    }

    @Test
    void onlyImagesUpTo1MbAndOnlyAdmins() throws Exception {
        upload(admin, new MockMultipartFile("file", "logo.txt", "text/plain", "hello".getBytes()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.file").value("Upload the logo as a PNG, JPEG or WEBP image."));
        byte[] big = Arrays.copyOf(PNG, 1024 * 1024 + 1);
        upload(admin, new MockMultipartFile("file", "big.png", "image/png", big))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.file").value("The logo can be at most 1 MB. Choose a smaller image."));

        String email = "teacher@" + school.code() + ".akshara.test";
        api.createUser(admin, "A Teacher", email, List.of("TEACHER"));
        Session teacher = api.login(school.code(), email, TestApi.PASSWORD);
        upload(teacher, png("crest.png")).andExpect(status().isForbidden());
        api.delete("/api/school/profile/logo", teacher.accessToken()).andExpect(status().isForbidden());
    }

    @Test
    void anotherSchoolCannotDownloadIt() throws Exception {
        String logo = TestApi.read(upload(admin, png("crest.png")).andExpect(status().isOk()), "$.logoFileId");
        School other = api.signup();
        Session otherAdmin = api.login(other);
        api.get("/api/files/" + logo, otherAdmin.accessToken()).andExpect(status().isNotFound());
    }
}
