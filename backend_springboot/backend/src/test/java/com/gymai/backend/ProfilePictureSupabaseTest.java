package com.gymai.backend;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.ResultActions;

import com.gymai.backend.entity.User;

/**
 * The real upload endpoint with Supabase Storage switched on (pointing at a fake Supabase), i.e. how the
 * deployed app behaves: pictures leave the server's disk and the user keeps a public URL.
 */
@TestPropertySource(properties = {
    "app.storage.supabase.key=sb_secret_integration-test",
    "app.storage.supabase.bucket=pics",
    "app.upload-dir=target/test-uploads-supabase"
})
class ProfilePictureSupabaseTest extends AbstractApiTest {

    private static final FakeSupabaseServer FAKE = new FakeSupabaseServer();
    private static final byte[] JPEG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0, 16, 'J', 'F', 'I', 'F', 0, 1};
    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 13};

    @DynamicPropertySource
    static void supabase(DynamicPropertyRegistry registry) {
        registry.add("app.storage.supabase.url", FAKE::url);
    }

    @AfterAll
    static void stopFake() {
        FAKE.close();
    }

    @BeforeEach
    void resetFake() {
        FAKE.reset();
    }

    private String publicPrefix() {
        return FAKE.url() + "/storage/v1/object/public/pics/";
    }

    private ResultActions upload(User user, String filename, String contentType, byte[] bytes) throws Exception {
        return mvc.perform(multipart("/api/users/me/profile-picture")
            .file(new MockMultipartFile("file", filename, contentType, bytes))
            .header("Authorization", bearer(user)));
    }

    private String storedUrl(User user) {
        return users.findById(user.getId()).orElseThrow().getProfilePictureUrl();
    }

    @Test
    void theUploadedPictureGoesToSupabaseAndTheUserKeepsItsPublicUrl() throws Exception {
        User u = newUser("Cloud");
        upload(u, "me.png", "image/png", PNG)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.profilePictureUrl").value(org.hamcrest.Matchers.startsWith(publicPrefix())));

        String url = storedUrl(u);
        assertTrue(url.startsWith(publicPrefix()) && url.endsWith(".png"), url);

        assertEquals(1, FAKE.requests.size());
        FakeSupabaseServer.Recorded req = FAKE.requests.get(0);
        assertEquals("POST", req.method());
        assertEquals("image/png", req.headers().getFirst("Content-Type"));
        assertEquals(url, publicPrefix() + req.path().substring("/storage/v1/object/pics/".length()));
        assertEquals(PNG.length, req.body().length);
    }

    @Test
    void replacingAPictureRemovesTheOldOneFromTheBucketAfterTheNewOneIsSaved() throws Exception {
        User u = newUser("Swap");
        upload(u, "one.jpg", "image/jpeg", JPEG).andExpect(status().isOk());
        String first = storedUrl(u);
        upload(u, "two.png", "image/png", PNG).andExpect(status().isOk());
        String second = storedUrl(u);

        assertFalse(first.equals(second));
        assertEquals(3, FAKE.requests.size());
        assertEquals("POST", FAKE.requests.get(0).method());
        assertEquals("POST", FAKE.requests.get(1).method());
        FakeSupabaseServer.Recorded delete = FAKE.requests.get(2);
        assertEquals("DELETE", delete.method());
        assertTrue(delete.bodyText().contains(first.substring(publicPrefix().length())), delete.bodyText());
        assertFalse(delete.bodyText().contains(second.substring(publicPrefix().length())), "the new picture must stay");
    }

    @Test
    void ifSupabaseIsDownTheUploadFailsCleanlyAndTheOldPictureIsKept() throws Exception {
        User u = newUser("Down");
        upload(u, "one.jpg", "image/jpeg", JPEG).andExpect(status().isOk());
        String before = storedUrl(u);
        FAKE.reset();

        FAKE.status = 503;
        upload(u, "two.png", "image/png", PNG).andExpect(status().isBadGateway());

        assertEquals(before, storedUrl(u), "a failed upload must not change or delete the current picture");
        assertTrue(FAKE.requests.stream().noneMatch(r -> r.method().equals("DELETE")));
    }

    @Test
    void invalidFilesNeverReachSupabase() throws Exception {
        User u = newUser("Evil");
        upload(u, "photo.jpg", "image/jpeg", "<html><script>alert(1)</script></html>".getBytes(StandardCharsets.UTF_8))
            .andExpect(status().isBadRequest());
        assertTrue(FAKE.requests.isEmpty());
        assertNull(storedUrl(u));
    }

    @Test
    void anOldLocalPathInTheDatabaseIsLeftAloneAndReplaced() throws Exception {
        // Pictures saved before Supabase Storage was switched on look like "/uploads/profile-pictures/<uuid>.png".
        User u = newUser("Legacy");
        u.setProfilePictureUrl("/uploads/profile-pictures/11111111-1111-1111-1111-111111111111.png");
        users.save(u);

        upload(u, "new.png", "image/png", PNG).andExpect(status().isOk());

        assertTrue(storedUrl(u).startsWith(publicPrefix()));
        assertEquals(1, FAKE.requests.size(), "only the upload; nothing to delete in the bucket");
        assertEquals("POST", FAKE.requests.get(0).method());
    }
}
