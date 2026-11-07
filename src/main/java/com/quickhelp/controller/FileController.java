package com.quickhelp.controller;

import com.quickhelp.entity.AssistantProfile;
import com.quickhelp.entity.User;
import com.quickhelp.repository.AssistantProfileRepository;
import com.quickhelp.repository.UserRepository;
import com.quickhelp.security.CustomUserDetails;
import com.quickhelp.service.FileStorageService;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

@RestController
@RequestMapping("/api/files")
public class FileController {

    private final FileStorageService fileStorageService;
    private final UserRepository userRepository;
    private final AssistantProfileRepository assistantProfileRepository;

    public FileController(
            FileStorageService fileStorageService,
            UserRepository userRepository,
            AssistantProfileRepository assistantProfileRepository) {
        this.fileStorageService = fileStorageService;
        this.userRepository = userRepository;
        this.assistantProfileRepository = assistantProfileRepository;
    }

    @PostMapping("/upload-photo")
    public ResponseEntity<Map<String, Object>> uploadProfilePhoto(
            @RequestParam("file") MultipartFile file,
            @AuthenticationPrincipal CustomUserDetails currentUser) {
        String url = fileStorageService.storePublicProfileImage(file);
        userRepository.findById(currentUser.getId()).ifPresent(u -> {
            u.setProfilePhotoUrl(url);
            userRepository.save(u);
        });
        assistantProfileRepository.findByUserId(currentUser.getId()).ifPresent(ap -> {
            ap.setProfilePhotoUrl(url);
            assistantProfileRepository.save(ap);
        });
        return ResponseEntity.ok(Map.of(
                "success", true,
                "url", url,
                "message", "Profile photo uploaded successfully."
        ));
    }

    @PostMapping("/upload-document")
    public ResponseEntity<Map<String, Object>> uploadPrivateDocument(
            @RequestParam("file") MultipartFile file,
            @AuthenticationPrincipal CustomUserDetails currentUser) {
        String safeName = fileStorageService.storePrivateDocument(file);
        User user = userRepository.findById(currentUser.getId()).orElse(null);
        if (user != null) {
            AssistantProfile ap = assistantProfileRepository.findByUserId(user.getId()).orElse(null);
            if (ap != null) {
                ap.setIdentityDocumentPath(safeName);
                assistantProfileRepository.save(ap);
            }
        }
        return ResponseEntity.ok(Map.of(
                "success", true,
                "documentReference", safeName,
                "message", "Verification document stored securely in private storage."
        ));
    }

    @GetMapping("/public/{filename:.+}")
    public ResponseEntity<Resource> servePublicFile(@PathVariable String filename) throws Exception {
        Path file = fileStorageService.resolvePublicFile(filename);
        Resource resource = new UrlResource(file.toUri());
        String contentType = Files.probeContentType(file);
        if (contentType == null) {
            contentType = MediaType.APPLICATION_OCTET_STREAM_VALUE;
        }
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(contentType))
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"" + file.getFileName().toString() + "\"")
                .body(resource);
    }
}
