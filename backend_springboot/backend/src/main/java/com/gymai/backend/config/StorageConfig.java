package com.gymai.backend.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.gymai.backend.storage.LocalProfilePictureStorage;
import com.gymai.backend.storage.ProfilePictureStorage;
import com.gymai.backend.storage.SupabaseProfilePictureStorage;

/**
 * Chooses where profile pictures are kept:
 * <ul>
 *   <li>{@code SUPABASE_URL} not set  -> the server's own disk (local development, tests)</li>
 *   <li>{@code SUPABASE_URL} set      -> a Supabase Storage bucket (deployed app)</li>
 * </ul>
 */
@Configuration
public class StorageConfig {

    private static final Logger log = LoggerFactory.getLogger(StorageConfig.class);

    @Bean
    public ProfilePictureStorage profilePictureStorage(
            @Value("${app.upload-dir:uploads}") String uploadRoot,
            @Value("${app.storage.supabase.url:}") String supabaseUrl,
            @Value("${app.storage.supabase.key:}") String supabaseKey,
            @Value("${app.storage.supabase.bucket:profile-pictures}") String supabaseBucket) {

        if (supabaseUrl.isBlank()) {
            log.info("Profile pictures: storing on local disk ({}). Set SUPABASE_URL to use Supabase Storage instead.", uploadRoot);
            return new LocalProfilePictureStorage(uploadRoot);
        }
        if (supabaseKey.isBlank()) {
            // Fail at startup rather than on the first upload.
            throw new IllegalStateException("SUPABASE_URL is set but SUPABASE_SECRET_KEY is missing");
        }
        log.info("Profile pictures: storing in Supabase Storage bucket '{}'.", supabaseBucket);
        return new SupabaseProfilePictureStorage(supabaseUrl, supabaseKey, supabaseBucket);
    }
}
