package com.gymai.backend.storage;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.UUID;
import java.util.regex.Pattern;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/**
 * Keeps pictures in a PUBLIC Supabase Storage bucket, so they survive restarts and redeploys of
 * the (ephemeral-disk) backend. Talks to the Storage REST API directly, so no extra library is needed.
 *
 * <ul>
 *   <li>Upload:  {@code POST   <project>/storage/v1/object/<bucket>/<name>}  (raw bytes)</li>
 *   <li>Delete:  {@code DELETE <project>/storage/v1/object/<bucket>}  with {@code {"prefixes":["<name>"]}}</li>
 *   <li>Read:    {@code <project>/storage/v1/object/public/<bucket>/<name>}  (stored on the user; the
 *       browser/app loads it straight from Supabase, with no login needed)</li>
 * </ul>
 *
 * The secret key lives only on the server (it bypasses all access rules) and is never logged or sent
 * to the app. Pictures get random, unguessable names; because a new upload always gets a new name,
 * they can be cached forever.
 */
public class SupabaseProfilePictureStorage implements ProfilePictureStorage {

    private static final Logger log = LoggerFactory.getLogger(SupabaseProfilePictureStorage.class);

    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(20);
    private static final Pattern SAFE_BUCKET = Pattern.compile("[A-Za-z0-9._-]+");
    // The only object names this class ever creates, and therefore the only ones it will ever delete.
    private static final Pattern OWN_OBJECT =
        Pattern.compile("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\\.(jpg|png|webp)");

    private final String storageBase;   // https://<ref>.supabase.co/storage/v1
    private final String bucket;
    private final String secretKey;
    private final String publicPrefix;  // <storageBase>/object/public/<bucket>/
    private final HttpClient http;

    public SupabaseProfilePictureStorage(String projectUrl, String secretKey, String bucket) {
        this(projectUrl, secretKey, bucket,
            HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).connectTimeout(Duration.ofSeconds(5)).build());
    }

    SupabaseProfilePictureStorage(String projectUrl, String secretKey, String bucket, HttpClient http) {
        if (bucket == null || !SAFE_BUCKET.matcher(bucket).matches()) {
            throw new IllegalArgumentException("SUPABASE_BUCKET may only contain letters, digits, '.', '_' and '-'");
        }
        this.storageBase = normalizeStorageBase(projectUrl);
        this.secretKey = secretKey;
        this.bucket = bucket;
        this.publicPrefix = storageBase + "/object/public/" + bucket + "/";
        this.http = http;
    }

    /** Accepts "https://abc.supabase.co", with or without a trailing slash or "/storage/v1". */
    private static String normalizeStorageBase(String projectUrl) {
        String base = projectUrl.trim();
        while (base.endsWith("/")) {
            base = base.substring(0, base.length() - 1);
        }
        if (base.endsWith("/storage/v1")) {
            base = base.substring(0, base.length() - "/storage/v1".length());
        }
        URI uri = URI.create(base);
        if (uri.getHost() == null || !("https".equals(uri.getScheme()) || "http".equals(uri.getScheme()))) {
            throw new IllegalArgumentException("SUPABASE_URL must look like https://<project-ref>.supabase.co");
        }
        return base + "/storage/v1";
    }

    @Override
    public String store(byte[] bytes, String extension, String contentType) {
        String objectName = UUID.randomUUID() + extension;
        HttpRequest request = authorized(HttpRequest.newBuilder(URI.create(storageBase + "/object/" + bucket + "/" + objectName)))
            .timeout(REQUEST_TIMEOUT)
            .header("Content-Type", contentType)
            .header("x-upsert", "false")
            .header("cache-control", "max-age=31536000")
            .POST(HttpRequest.BodyPublishers.ofByteArray(bytes))
            .build();

        try {
            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() / 100 == 2) {
                return publicPrefix + objectName;
            }
            log.error("Supabase Storage rejected the profile picture upload: HTTP {} {}",
                response.statusCode(), abbreviate(response.body()));
        } catch (IOException e) {
            log.error("Could not reach Supabase Storage: {}", e.toString());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.error("Interrupted while uploading the profile picture");
        }
        throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Could not save the picture right now. Please try again.");
    }

    @Override
    public void delete(String url) {
        if (url == null || !url.startsWith(publicPrefix)) {
            return; // not one of ours (old local path, other bucket, other host, ...)
        }
        String objectName = url.substring(publicPrefix.length());
        if (!OWN_OBJECT.matcher(objectName).matches()) {
            return;
        }

        HttpRequest request = authorized(HttpRequest.newBuilder(URI.create(storageBase + "/object/" + bucket)))
            .timeout(REQUEST_TIMEOUT)
            .header("Content-Type", "application/json")
            // objectName passed the strict pattern above, so it is safe to put in JSON as-is.
            .method("DELETE", HttpRequest.BodyPublishers.ofString("{\"prefixes\":[\"" + objectName + "\"]}"))
            .build();

        try {
            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() / 100 != 2) {
                log.warn("Could not delete old profile picture {}: HTTP {} {}",
                    objectName, response.statusCode(), abbreviate(response.body()));
            }
        } catch (IOException e) {
            log.warn("Could not delete old profile picture {}: {}", objectName, e.toString());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /**
     * New-style secret keys ("sb_secret_...") are not JWTs and go in the apikey header only; the older
     * service_role JWT keys are sent both ways, as Supabase's own clients do.
     */
    private HttpRequest.Builder authorized(HttpRequest.Builder builder) {
        builder.header("apikey", secretKey);
        if (!secretKey.startsWith("sb_")) {
            builder.header("Authorization", "Bearer " + secretKey);
        }
        return builder;
    }

    private static String abbreviate(String body) {
        if (body == null) {
            return "";
        }
        return body.length() <= 300 ? body : body.substring(0, 300) + "...";
    }
}
