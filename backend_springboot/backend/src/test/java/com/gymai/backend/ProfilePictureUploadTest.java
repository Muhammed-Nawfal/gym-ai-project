package com.gymai.backend;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.ResultActions;

import com.gymai.backend.entity.User;

/** Profile picture uploads: only real JPG/PNG/WebP images, with names chosen by the server. */
@TestPropertySource(properties = "app.upload-dir=target/test-uploads")
class ProfilePictureUploadTest extends AbstractApiTest {

    private static final byte[] JPEG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0, 16, 'J', 'F', 'I', 'F', 0, 1};
    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 13};
    private static final byte[] WEBP = {'R', 'I', 'F', 'F', 1, 2, 3, 4, 'W', 'E', 'B', 'P', 'V', 'P', '8', ' '};
    private static final Path UPLOAD_DIR = Path.of("target", "test-uploads", "profile-pictures");

    private ResultActions upload(User user, String filename, String contentType, byte[] bytes) throws Exception {
        return mvc.perform(multipart("/api/users/me/profile-picture")
            .file(new MockMultipartFile("file", filename, contentType, bytes))
            .header("Authorization", bearer(user)));
    }

    private String uploadedUrl(User user) {
        return users.findById(user.getId()).orElseThrow().getProfilePictureUrl();
    }

    private Path onDisk(String url) {
        return UPLOAD_DIR.resolve(Path.of(url).getFileName());
    }

    @Test
    void acceptsJpegPngAndWebp() throws Exception {
        User u = newUser("Pic");
        for (Object[] c : new Object[][] {{"a.jpg", "image/jpeg", JPEG, ".jpg"}, {"a.png", "image/png", PNG, ".png"}, {"a.webp", "image/webp", WEBP, ".webp"}}) {
            upload(u, (String) c[0], (String) c[1], (byte[]) c[2]).andExpect(status().isOk());
            String url = uploadedUrl(u);
            assertTrue(url.startsWith("/uploads/profile-pictures/") && url.endsWith((String) c[3]), url);
            assertTrue(Files.exists(onDisk(url)));
        }
    }

    @Test
    void rejectsFilesThatAreNotRealImages() throws Exception {
        User u = newUser("Evil");
        byte[] html = "<html><script>alert(1)</script></html>".getBytes(StandardCharsets.UTF_8);
        byte[] svg = "<svg xmlns='http://www.w3.org/2000/svg'><script>alert(1)</script></svg>".getBytes(StandardCharsets.UTF_8);
        byte[] gif = "GIF89a....".getBytes(StandardCharsets.UTF_8);

        // Claiming to be a JPEG (by name and Content-Type) isn't enough - the bytes decide.
        upload(u, "photo.jpg", "image/jpeg", html).andExpect(status().isBadRequest());
        upload(u, "photo.svg", "image/svg+xml", svg).andExpect(status().isBadRequest());
        upload(u, "photo.gif", "image/gif", gif).andExpect(status().isBadRequest());
        upload(u, "run.sh", "application/octet-stream", "#!/bin/sh".getBytes(StandardCharsets.UTF_8)).andExpect(status().isBadRequest());
        upload(u, "empty.jpg", "image/jpeg", new byte[0]).andExpect(status().isBadRequest());
        assertNull(uploadedUrl(u));
    }

    @Test
    void storedNameAndExtensionAreChosenByTheServer() throws Exception {
        User u = newUser("Name");
        // A real PNG uploaded under a dangerous name is stored as <random>.png
        upload(u, "../../evil.html", "text/html", PNG).andExpect(status().isOk());
        String url = uploadedUrl(u);
        assertTrue(url.endsWith(".png"), url);
        assertFalse(url.contains("evil"));
        assertFalse(url.contains(".."));
    }

    @Test
    void replacingAPictureDeletesTheOldOne() throws Exception {
        User u = newUser("Swap");
        upload(u, "one.jpg", "image/jpeg", JPEG).andExpect(status().isOk());
        String first = uploadedUrl(u);
        upload(u, "two.png", "image/png", PNG).andExpect(status().isOk());
        String second = uploadedUrl(u);

        assertFalse(Files.exists(onDisk(first)), "old picture should be gone");
        assertTrue(Files.exists(onDisk(second)));
    }

    @Test
    void uploadingNeverDeletesFilesOutsideTheUploadFolder() throws Exception {
        User u = newUser("Safe");
        Path precious = Files.createTempFile("precious", ".txt");
        try {
            // Pretend the DB holds a bad value (e.g. from before profilePictureUrl was locked down).
            for (String bad : new String[] {precious.toAbsolutePath().toString(), "/uploads/profile-pictures/../../../" + precious.toAbsolutePath()}) {
                u.setProfilePictureUrl(bad);
                users.save(u);
                upload(u, "new.jpg", "image/jpeg", JPEG).andExpect(status().isOk());
                assertTrue(Files.exists(precious), "file outside the upload folder must survive: " + bad);
            }
        } finally {
            Files.deleteIfExists(precious);
        }
    }

    @Test
    void uploadedPicturesAreServedPublicallyWithTheRightType() throws Exception {
        User u = newUser("Serve");
        upload(u, "me.png", "image/png", PNG).andExpect(status().isOk());
        String url = uploadedUrl(u);
        // Pictures load in <Image> tags without an Authorization header.
        mvc.perform(get(url)).andExpect(status().isOk())
            .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header().string("X-Content-Type-Options", "nosniff"));
    }

    @Test
    void anonymousUploadsAreRejected() throws Exception {
        mvc.perform(multipart("/api/users/me/profile-picture").file(new MockMultipartFile("file", "a.jpg", "image/jpeg", JPEG)))
            .andExpect(status().is4xxClientError());
    }
}
