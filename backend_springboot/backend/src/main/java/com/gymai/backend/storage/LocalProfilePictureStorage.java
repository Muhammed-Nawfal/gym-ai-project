package com.gymai.backend.storage;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/**
 * Keeps pictures on the server's disk under {@code <upload-dir>/profile-pictures} and serves them
 * from {@code /uploads/**}. Fine for local development; on hosts with an ephemeral disk (Render's
 * free tier) the files disappear on restart, which is why production uses Supabase Storage instead.
 */
public class LocalProfilePictureStorage implements ProfilePictureStorage {

    static final String URL_PREFIX = "/uploads/profile-pictures/";

    private static final Logger log = LoggerFactory.getLogger(LocalProfilePictureStorage.class);

    private final Path pictureDir;

    public LocalProfilePictureStorage(String uploadRoot) {
        this.pictureDir = Paths.get(uploadRoot, "profile-pictures");
    }

    @Override
    public String store(byte[] bytes, String extension, String contentType) {
        try {
            Files.createDirectories(pictureDir);
            String fileName = UUID.randomUUID() + extension;
            Files.write(pictureDir.resolve(fileName), bytes);
            return URL_PREFIX + fileName;
        } catch (IOException e) {
            log.error("Failed to store profile picture on disk", e);
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Could not save the picture. Please try again.");
        }
    }

    /** Deletes a previously uploaded picture, but only ever inside the profile-pictures folder. */
    @Override
    public void delete(String url) {
        if (url == null || !url.startsWith(URL_PREFIX)) {
            return;
        }
        try {
            Path fileName = Paths.get(url).getFileName();
            Path dir = pictureDir.normalize();
            Path target = dir.resolve(fileName).normalize();
            if (target.startsWith(dir)) {
                Files.deleteIfExists(target);
            }
        } catch (IOException | RuntimeException e) {
            log.warn("Failed to delete old profile picture: {}", e.getMessage());
        }
    }
}
