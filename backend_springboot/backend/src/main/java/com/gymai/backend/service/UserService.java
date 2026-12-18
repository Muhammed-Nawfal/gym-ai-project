package com.gymai.backend.service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.*;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.security.core.userdetails.UsernameNotFoundException;

import com.gymai.backend.dto.UserResponse;
import com.gymai.backend.entity.User;
import com.gymai.backend.repository.UserRepository;

@Service
public class UserService {

    private final UserRepository userRepository;

    public UserService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    public UserResponse toUserResponse(User u) {
        UserResponse r = new UserResponse();
        r.setId(u.getId());
        r.setFirstName(u.getFirstName());
        r.setLastName(u.getLastName());
        r.setUserName(u.getUserName());
        r.setEmail(u.getEmail());
        r.setProfilePictureUrl(u.getProfilePictureUrl());
        r.setHeight(u.getHeight());
        r.setWeight(u.getWeight());
        r.setGoalWeight(u.getGoalWeight());
        r.setUserGoal(u.getUserGoal());
        r.setDob(u.getDob());
        r.setSkillLevel(u.getSkillLevel());
        r.setCreatedAt(u.getCreatedAt());
        r.setUpdatedAt(u.getUpdatedAt());
        return r;
    }

    public User registerUser(User user){

        if(userRepository.findByUserName(user.getUserName()).isPresent()){
            throw new IllegalArgumentException("Username already exists");
        }
        if(userRepository.findByEmail(user.getEmail()).isPresent()){
            throw new IllegalArgumentException("Email already exists. Log in with your existing account");
        }
        
        //TODO: Password hasing
        return userRepository.save(user);
    }

    public User getUserById(Long id) {
        return userRepository.findById(id).orElseThrow();
    }

    public User getUserByUserName(String userName) {
        return userRepository.findByUserName(userName)
            .orElseThrow(() -> new UsernameNotFoundException("Unable to find user"));
    } 

    public User getUserByEmail(String email) {
        return userRepository.findByEmail(email)
            .orElseThrow(() -> new UsernameNotFoundException("Unable to find user"));
    } 

    public User updateUser(String email, User updatedUser) {
        User user = userRepository.findByEmail(email)
            .orElseThrow(() -> new UsernameNotFoundException("Unable to find user"));

        // Apply only fields allowed to change
        user.setFirstName(updatedUser.getFirstName());
        user.setLastName(updatedUser.getLastName());
        user.setHeight(updatedUser.getHeight());
        user.setWeight(updatedUser.getWeight());
        user.setGoalWeight(updatedUser.getGoalWeight());
        user.setDob(updatedUser.getDob());
        // profilePictureUrl is deliberately NOT editable here: it is only set by the upload endpoint.
        user.setSkillLevel(updatedUser.getSkillLevel());
        user.setUserGoal(updatedUser.getUserGoal());

        user.setUpdatedAt(java.time.LocalDateTime.now());

        return userRepository.save(user);
    }

    // Root folder for uploaded files (app.upload-dir). Pictures go in <root>/profile-pictures.
    @Value("${app.upload-dir:uploads}")
    private String uploadRoot;

    private static final String PROFILE_PICTURE_URL_PREFIX = "/uploads/profile-pictures/";

    /**
     * Saves a profile picture and returns its public URL. Only real JPEG, PNG and WebP images are
     * accepted. The type is detected from the file's own bytes (the filename and Content-Type header
     * are chosen by the client, so they can't be trusted), and the stored name/extension is always
     * generated here.
     */
    public String saveProfilePicture(MultipartFile file, String userEmail) {
        String extension = detectImageExtension(file);

        try {
            Path pictureDir = profilePictureDir();
            Files.createDirectories(pictureDir);

            String fileName = UUID.randomUUID() + extension;
            Path filePath = pictureDir.resolve(fileName);

            try (var in = file.getInputStream()) {
                Files.copy(in, filePath, StandardCopyOption.REPLACE_EXISTING);
            }

            User user = getUserByEmail(userEmail);

            if (user.getProfilePictureUrl() != null && !user.getProfilePictureUrl().isEmpty()) {
                deleteOldProfilePicture(user.getProfilePictureUrl());
            }

            String fileUrl = PROFILE_PICTURE_URL_PREFIX + fileName;
            user.setProfilePictureUrl(fileUrl);
            userRepository.save(user);

            return fileUrl;
        }
        catch (IOException e) {
            throw new RuntimeException("Failed to store file", e);
        }
    }

    private Path profilePictureDir() {
        return Paths.get(uploadRoot, "profile-pictures");
    }

    /** Returns ".jpg", ".png" or ".webp" based on the file's magic bytes, or rejects the upload. */
    static String detectImageExtension(MultipartFile file) {
        byte[] head;
        try (var in = file.getInputStream()) {
            head = in.readNBytes(12);
        } catch (IOException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Could not read the uploaded file");
        }

        if (head.length >= 3
                && (head[0] & 0xFF) == 0xFF && (head[1] & 0xFF) == 0xD8 && (head[2] & 0xFF) == 0xFF) {
            return ".jpg";
        }
        if (head.length >= 8
                && (head[0] & 0xFF) == 0x89 && head[1] == 'P' && head[2] == 'N' && head[3] == 'G'
                && head[4] == 0x0D && head[5] == 0x0A && head[6] == 0x1A && head[7] == 0x0A) {
            return ".png";
        }
        if (head.length >= 12
                && head[0] == 'R' && head[1] == 'I' && head[2] == 'F' && head[3] == 'F'
                && head[8] == 'W' && head[9] == 'E' && head[10] == 'B' && head[11] == 'P') {
            return ".webp";
        }
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Profile picture must be a JPG, PNG or WebP image");
    }

    /** Deletes a previously uploaded picture, but only ever inside the profile-pictures folder. */
    private void deleteOldProfilePicture(String oldUrl){
        if (!oldUrl.startsWith(PROFILE_PICTURE_URL_PREFIX)) {
            return;
        }
        try{
            Path fileName = Paths.get(oldUrl).getFileName();
            Path pictureDir = profilePictureDir().normalize();
            Path target = pictureDir.resolve(fileName).normalize();
            if (target.startsWith(pictureDir)) {
                Files.deleteIfExists(target);
            }
        }
        catch (IOException | RuntimeException e) {
            System.err.println("Failed to delete old profile picture: " + e.getMessage());
        }
    }

}
