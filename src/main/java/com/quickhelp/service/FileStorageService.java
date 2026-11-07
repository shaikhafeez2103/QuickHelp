package com.quickhelp.service;

import com.quickhelp.exception.ApiException;
import org.apache.tika.Tika;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.Set;
import java.util.UUID;

@Service
public class FileStorageService {

    private static final long MAX_FILE_SIZE = 5L * 1024L * 1024L; // 5 MB
    private static final Set<String> ALLOWED_IMAGE_EXTENSIONS = Set.of("jpg", "jpeg", "png", "webp");
    private static final Set<String> ALLOWED_IMAGE_MIMES = Set.of("image/jpeg", "image/png", "image/webp");
    private static final Set<String> ALLOWED_DOC_EXTENSIONS = Set.of("jpg", "jpeg", "png", "pdf");
    private static final Set<String> ALLOWED_DOC_MIMES = Set.of("image/jpeg", "image/png", "application/pdf");

    private final Path publicDir;
    private final Path privateDir;
    private final Tika tika = new Tika();

    public FileStorageService(@Value("${app.upload.dir:uploads}") String uploadDir) {
        Path root = Paths.get(uploadDir).toAbsolutePath().normalize();
        this.publicDir = root.resolve("public").normalize();
        this.privateDir = root.resolve("private").normalize();
        try {
            Files.createDirectories(this.publicDir);
            Files.createDirectories(this.privateDir);
        } catch (IOException e) {
            throw new RuntimeException("Could not initialize secure upload directories", e);
        }
    }

    public String storePublicProfileImage(MultipartFile file) {
        validateFile(file, ALLOWED_IMAGE_EXTENSIONS, ALLOWED_IMAGE_MIMES);
        String ext = getExtension(file.getOriginalFilename());
        String safeFilename = "avatar-" + UUID.randomUUID() + "." + ext;
        Path target = this.publicDir.resolve(safeFilename).normalize();
        if (!target.startsWith(this.publicDir)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid file path.");
        }
        try (InputStream in = file.getInputStream()) {
            Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException ex) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "Failed to save uploaded image.");
        }
        return "/api/files/public/" + safeFilename;
    }

    public String storePrivateDocument(MultipartFile file) {
        validateFile(file, ALLOWED_DOC_EXTENSIONS, ALLOWED_DOC_MIMES);
        String ext = getExtension(file.getOriginalFilename());
        String safeFilename = "doc-" + UUID.randomUUID() + "." + ext;
        Path target = this.privateDir.resolve(safeFilename).normalize();
        if (!target.startsWith(this.privateDir)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid file path.");
        }
        try (InputStream in = file.getInputStream()) {
            Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException ex) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "Failed to save private document.");
        }
        return safeFilename;
    }

    public Path resolvePublicFile(String filename) {
        if (!StringUtils.hasText(filename) || filename.contains("..") || filename.contains("/") || filename.contains("\\")) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid filename.");
        }
        Path target = this.publicDir.resolve(filename).normalize();
        if (!target.startsWith(this.publicDir) || !Files.exists(target)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "Requested file not found.");
        }
        return target;
    }

    private void validateFile(MultipartFile file, Set<String> allowedExts, Set<String> allowedMimes) {
        if (file == null || file.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Uploaded file cannot be empty.");
        }
        if (file.getSize() > MAX_FILE_SIZE) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "File size exceeds maximum limit of 5 MB.");
        }
        String originalName = file.getOriginalFilename();
        if (!StringUtils.hasText(originalName) || originalName.contains("..")) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid filename.");
        }
        String ext = getExtension(originalName);
        if (!allowedExts.contains(ext)) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "Unsupported file extension '." + ext + "'. Allowed: " + allowedExts);
        }
        try (InputStream in = file.getInputStream()) {
            String detectedMime = tika.detect(in, originalName);
            if (detectedMime == null || !allowedMimes.contains(detectedMime.toLowerCase())) {
                throw new ApiException(HttpStatus.BAD_REQUEST,
                        "File content validation failed. Detected type '" + detectedMime + "' is not permitted.");
            }
        } catch (IOException ex) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Could not inspect uploaded file content.");
        }
    }

    private String getExtension(String filename) {
        if (filename == null) return "";
        int idx = filename.lastIndexOf('.');
        if (idx < 0 || idx == filename.length() - 1) return "";
        return filename.substring(idx + 1).toLowerCase();
    }
}
