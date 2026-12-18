package com.gymai.backend.storage;

/**
 * Where profile pictures live. The rest of the app only knows this interface, so the picture
 * can be kept on local disk (development) or in Supabase Storage (production, where the
 * server's own disk is wiped on every restart).
 */
public interface ProfilePictureStorage {

    /**
     * Saves an already validated image and returns the URL to store on the user. The URL is either
     * relative to this server ({@code /uploads/...}) or absolute (a public Supabase URL); the app
     * handles both.
     *
     * @param extension   ".jpg", ".png" or ".webp" (chosen by the server from the file's own bytes)
     * @param contentType the matching MIME type
     * @throws org.springframework.web.server.ResponseStatusException if the picture could not be saved
     */
    String store(byte[] bytes, String extension, String contentType);

    /**
     * Best-effort removal of a picture this storage previously returned from {@link #store}.
     * Never throws, and never touches anything that isn't one of its own pictures (old database values,
     * pictures from the other kind of storage, or foreign URLs are ignored).
     */
    void delete(String url);
}
