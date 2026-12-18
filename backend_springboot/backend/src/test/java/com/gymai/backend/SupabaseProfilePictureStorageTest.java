package com.gymai.backend;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;
import java.util.regex.Pattern;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import com.gymai.backend.config.StorageConfig;
import com.gymai.backend.storage.LocalProfilePictureStorage;
import com.gymai.backend.storage.ProfilePictureStorage;
import com.gymai.backend.storage.SupabaseProfilePictureStorage;

/**
 * What the backend sends to Supabase Storage, checked against a fake server (no network, no real keys).
 * The request shapes follow Supabase's Storage REST API.
 */
class SupabaseProfilePictureStorageTest {

    private static final String SECRET = "sb_secret_unit-test-key";
    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 1, 2, 3, 4};
    private static final Pattern UUID_PNG = Pattern.compile("[0-9a-f-]{36}\\.png");

    private FakeSupabaseServer fake;
    private SupabaseProfilePictureStorage storage;

    @BeforeEach
    void start() {
        fake = new FakeSupabaseServer();
        storage = new SupabaseProfilePictureStorage(fake.url(), SECRET, "pics");
    }

    @AfterEach
    void stop() {
        fake.close();
    }

    private String publicPrefix() {
        return fake.url() + "/storage/v1/object/public/pics/";
    }

    // ---- store -------------------------------------------------------------------------------------

    @Test
    void uploadsRawBytesToTheBucketAndReturnsThePublicUrl() {
        String url = storage.store(PNG, ".png", "image/png");

        assertEquals(1, fake.requests.size());
        FakeSupabaseServer.Recorded req = fake.requests.get(0);
        assertEquals("POST", req.method());
        assertTrue(req.path().startsWith("/storage/v1/object/pics/"), req.path());
        String name = req.path().substring("/storage/v1/object/pics/".length());
        assertTrue(UUID_PNG.matcher(name).matches(), "server-chosen random name: " + name);

        assertArrayEquals(PNG, req.body());
        assertEquals("image/png", req.headers().getFirst("Content-Type"));
        assertEquals("false", req.headers().getFirst("x-upsert"));
        assertEquals("max-age=31536000", req.headers().getFirst("cache-control"));

        // The URL saved on the user is the public one, so the app loads it straight from Supabase.
        assertEquals(publicPrefix() + name, url);
    }

    @Test
    void newStyleSecretKeysAreSentInTheApikeyHeaderOnly() {
        storage.store(PNG, ".png", "image/png");
        FakeSupabaseServer.Recorded req = fake.requests.get(0);
        assertEquals(SECRET, req.headers().getFirst("apikey"));
        assertNull(req.headers().getFirst("Authorization"), "sb_secret_ keys are not JWTs and must not go in Authorization");
    }

    @Test
    void legacyServiceRoleKeysAreSentAsBothApikeyAndBearer() {
        String legacy = "eyJhbGciOiJIUzI1NiJ9.legacy.service-role";
        new SupabaseProfilePictureStorage(fake.url(), legacy, "pics").store(PNG, ".png", "image/png");
        FakeSupabaseServer.Recorded req = fake.requests.get(0);
        assertEquals(legacy, req.headers().getFirst("apikey"));
        assertEquals("Bearer " + legacy, req.headers().getFirst("Authorization"));
    }

    @Test
    void everyUploadGetsANewName() {
        String first = storage.store(PNG, ".png", "image/png");
        String second = storage.store(PNG, ".png", "image/png");
        assertFalse(first.equals(second));
    }

    @Test
    void projectUrlMayHaveATrailingSlashOrTheStoragePathAlready() {
        for (String variant : new String[] {fake.url() + "/", fake.url() + "/storage/v1", fake.url() + "/storage/v1/"}) {
            fake.reset();
            String url = new SupabaseProfilePictureStorage(variant, SECRET, "pics").store(PNG, ".png", "image/png");
            assertTrue(url.startsWith(publicPrefix()), url);
            assertTrue(fake.requests.get(0).path().startsWith("/storage/v1/object/pics/"), fake.requests.get(0).path());
        }
    }

    @Test
    void aRejectedUploadBecomesABadGatewayWithoutLeakingTheKeyOrSupabaseDetails() {
        for (int status : new int[] {400, 401, 403, 500, 503}) {
            fake.status = status;
            fake.responseBody = "{\"message\":\"internal detail about " + SECRET + "\"}";
            ResponseStatusException e = assertThrows(ResponseStatusException.class, () -> storage.store(PNG, ".png", "image/png"));
            assertEquals(HttpStatus.BAD_GATEWAY, e.getStatusCode(), "status " + status);
            assertFalse(String.valueOf(e.getReason()).contains(SECRET));
            assertFalse(String.valueOf(e.getReason()).contains("internal detail"));
        }
    }

    @Test
    void anUnreachableSupabaseBecomesABadGatewayToo() {
        fake.close();
        ResponseStatusException e = assertThrows(ResponseStatusException.class, () -> storage.store(PNG, ".png", "image/png"));
        assertEquals(HttpStatus.BAD_GATEWAY, e.getStatusCode());
    }

    // ---- delete ------------------------------------------------------------------------------------

    @Test
    void deletesOnlyThePictureItWasGiven() {
        String name = UUID.randomUUID() + ".png";
        storage.delete(publicPrefix() + name);

        assertEquals(1, fake.requests.size());
        FakeSupabaseServer.Recorded req = fake.requests.get(0);
        assertEquals("DELETE", req.method());
        assertEquals("/storage/v1/object/pics", req.path());
        assertEquals("{\"prefixes\":[\"" + name + "\"]}", req.bodyText());
        assertEquals(SECRET, req.headers().getFirst("apikey"));
    }

    @Test
    void ignoresAnythingThatIsNotOneOfItsOwnPictures() {
        String good = UUID.randomUUID() + ".jpg";
        String[] notOurs = {
            null,
            "",
            "/uploads/profile-pictures/" + good,                                   // old local-disk value
            "https://evil.example.com/storage/v1/object/public/pics/" + good,      // another host
            fake.url() + "/storage/v1/object/public/other-bucket/" + good,         // another bucket
            publicPrefix() + "../other/" + good,                                   // path trick
            publicPrefix() + "avatar.png",                                         // not a name we generate
            publicPrefix() + good + "\",\"x",                                      // JSON injection attempt
            publicPrefix() + "folder/" + good,
        };
        for (String url : notOurs) {
            storage.delete(url);
        }
        assertTrue(fake.requests.isEmpty(), "nothing should have reached Supabase: " + fake.requests);
    }

    @Test
    void aFailedDeleteNeverThrows() {
        String url = publicPrefix() + UUID.randomUUID() + ".webp";
        fake.status = 500;
        assertDoesNotThrow(() -> storage.delete(url));
        fake.close();
        assertDoesNotThrow(() -> storage.delete(url));
    }

    // ---- configuration -----------------------------------------------------------------------------

    @Test
    void rejectsUnsafeBucketNamesAndBadUrls() {
        assertThrows(IllegalArgumentException.class, () -> new SupabaseProfilePictureStorage(fake.url(), SECRET, "pics/../x"));
        assertThrows(IllegalArgumentException.class, () -> new SupabaseProfilePictureStorage(fake.url(), SECRET, ""));
        assertThrows(IllegalArgumentException.class, () -> new SupabaseProfilePictureStorage("not a url", SECRET, "pics"));
        assertThrows(IllegalArgumentException.class, () -> new SupabaseProfilePictureStorage("ftp://x.supabase.co", SECRET, "pics"));
    }

    @Test
    void storageConfigPicksLocalDiskUnlessSupabaseIsConfigured() {
        StorageConfig config = new StorageConfig();
        ProfilePictureStorage local = config.profilePictureStorage("target/test-uploads", "", "", "profile-pictures");
        assertInstanceOf(LocalProfilePictureStorage.class, local);

        ProfilePictureStorage remote = config.profilePictureStorage("target/test-uploads", fake.url(), SECRET, "pics");
        assertInstanceOf(SupabaseProfilePictureStorage.class, remote);

        // Half-configured is a mistake: fail at startup, not at the first upload.
        assertThrows(IllegalStateException.class, () -> config.profilePictureStorage("target/test-uploads", fake.url(), "  ", "pics"));
    }
}
