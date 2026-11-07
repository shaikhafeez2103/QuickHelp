package com.quickhelp.service;

import com.quickhelp.dto.*;
import com.quickhelp.entity.*;
import com.quickhelp.exception.ApiException;
import com.quickhelp.repository.AssistantProfileRepository;
import com.quickhelp.repository.CitizenProfileRepository;
import com.quickhelp.repository.UserRepository;
import com.quickhelp.security.JwtTokenProvider;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final CitizenProfileRepository citizenProfileRepository;
    private final AssistantProfileRepository assistantProfileRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenProvider jwtTokenProvider;
    private final ActivityLogService activityLogService;
    private final NotificationService notificationService;

    public AuthService(
            UserRepository userRepository,
            CitizenProfileRepository citizenProfileRepository,
            AssistantProfileRepository assistantProfileRepository,
            PasswordEncoder passwordEncoder,
            JwtTokenProvider jwtTokenProvider,
            ActivityLogService activityLogService,
            NotificationService notificationService) {
        this.userRepository = userRepository;
        this.citizenProfileRepository = citizenProfileRepository;
        this.assistantProfileRepository = assistantProfileRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtTokenProvider = jwtTokenProvider;
        this.activityLogService = activityLogService;
        this.notificationService = notificationService;
    }

    @Transactional
    public AuthResponse register(RegisterRequest req) {
        String normalizedEmail = req.getEmail().trim().toLowerCase();
        if (userRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            throw new ApiException(HttpStatus.CONFLICT, "An account with this email already exists.");
        }

        Role assignedRole = Role.CITIZEN;
        if (StringUtils.hasText(req.getRole())) {
            String requestedRole = req.getRole().trim().toUpperCase();
            if ("ADMIN".equals(requestedRole) || "ROLE_ADMIN".equals(requestedRole)) {
                throw new ApiException(HttpStatus.FORBIDDEN,
                        "Public registration for Admin accounts is strictly prohibited.");
            } else if ("ASSISTANT".equals(requestedRole) || "ROLE_ASSISTANT".equals(requestedRole)) {
                assignedRole = Role.ASSISTANT;
            } else if ("CITIZEN".equals(requestedRole) || "ROLE_CITIZEN".equals(requestedRole)) {
                assignedRole = Role.CITIZEN;
            } else {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid role specified.");
            }
        }

        User user = new User();
        user.setFullName(req.getFullName().trim());
        user.setEmail(normalizedEmail);
        user.setPhone(req.getPhone().trim());
        user.setPasswordHash(passwordEncoder.encode(req.getPassword()));
        user.setRole(assignedRole);
        user.setAddress(req.getAddress());
        user.setSuspended(false);
        user = userRepository.save(user);

        if (assignedRole == Role.CITIZEN) {
            CitizenProfile cp = new CitizenProfile();
            cp.setUser(user);
            cp.setAge(req.getAge());
            cp.setPreferredLanguage(StringUtils.hasText(req.getPreferredLanguage()) ? req.getPreferredLanguage() : "English / Hindi");
            cp.setAccessibilityNotes(req.getAccessibilityNotes());
            cp.setAddress(req.getAddress());
            citizenProfileRepository.save(cp);

            notificationService.createNotification(
                    user,
                    "Welcome to Quick Help!",
                    "Your Citizen account is ready. Browse Government, Railway, Banking, or Digital services and book a trusted assistant anytime at ₹60/hour.",
                    NotificationType.SYSTEM,
                    null
            );
        } else {
            AssistantProfile ap = new AssistantProfile();
            ap.setUser(user);
            ap.setFullName(user.getFullName());
            ap.setEmail(user.getEmail());
            ap.setPhone(user.getPhone());
            ap.setAddress(req.getAddress());
            ap.setSkills(StringUtils.hasText(req.getSkills()) ? req.getSkills() : "Public service guidance, form filling");
            ap.setExperience(StringUtils.hasText(req.getExperience()) ? req.getExperience() : "1+ year community assistance");
            ap.setLanguages(StringUtils.hasText(req.getLanguages()) ? req.getLanguages() : "English, Hindi");
            ap.setAvailability(StringUtils.hasText(req.getAvailability()) ? req.getAvailability() : "Mon-Sat, 9:00 AM - 6:00 PM");
            ap.setAvailable(true);
            ap.setVerificationStatus(ApplicationStatus.PENDING);
            assistantProfileRepository.save(ap);

            notificationService.createNotification(
                    user,
                    "Assistant Application Received",
                    "Your assistant profile is currently PENDING verification by our Admin team. Once approved, you can accept citizen booking requests.",
                    NotificationType.SYSTEM,
                    null
            );
        }

        activityLogService.log(user, "USER_REGISTERED", "User", user.getId(),
                "Registered new " + assignedRole + " account: " + user.getEmail());

        String token = jwtTokenProvider.generateToken(user);
        return new AuthResponse("Registration successful.", token, buildUserProfileDto(user));
    }

    @Transactional
    public AuthResponse login(LoginRequest req) {
        String email = req.getEmail().trim().toLowerCase();
        User user = userRepository.findByEmailIgnoreCase(email)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Invalid email or password."));

        if (!passwordEncoder.matches(req.getPassword(), user.getPasswordHash())) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Invalid email or password.");
        }

        if (user.isSuspended()) {
            throw new ApiException(HttpStatus.FORBIDDEN,
                    "Your account has been suspended by an administrator. Please contact Quick Help support.");
        }

        String token = jwtTokenProvider.generateToken(user);
        activityLogService.log(user, "USER_LOGIN", "User", user.getId(), "User logged in: " + user.getEmail());

        return new AuthResponse("Login successful.", token, buildUserProfileDto(user));
    }

    @Transactional(readOnly = true)
    public UserProfileDto getProfile(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "User not found."));
        return buildUserProfileDto(user);
    }

    @Transactional
    public UserProfileDto updateProfile(Long userId, UpdateProfileRequest req) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "User not found."));

        user.setFullName(req.getFullName().trim());
        user.setPhone(req.getPhone().trim());
        if (req.getAddress() != null) {
            user.setAddress(req.getAddress().trim());
        }
        if (StringUtils.hasText(req.getProfilePhotoUrl())) {
            user.setProfilePhotoUrl(req.getProfilePhotoUrl().trim());
        }
        user = userRepository.save(user);

        if (user.getRole() == Role.CITIZEN) {
            User finalUser = user;
            CitizenProfile cp = citizenProfileRepository.findByUserId(user.getId())
                    .orElseGet(() -> {
                        CitizenProfile created = new CitizenProfile();
                        created.setUser(finalUser);
                        return created;
                    });
            if (req.getAge() != null) cp.setAge(req.getAge());
            if (req.getEmergencyContactName() != null) cp.setEmergencyContactName(req.getEmergencyContactName());
            if (req.getEmergencyContactPhone() != null) cp.setEmergencyContactPhone(req.getEmergencyContactPhone());
            if (req.getPreferredLanguage() != null) cp.setPreferredLanguage(req.getPreferredLanguage());
            if (req.getAccessibilityNotes() != null) cp.setAccessibilityNotes(req.getAccessibilityNotes());
            if (req.getAddress() != null) cp.setAddress(req.getAddress());
            citizenProfileRepository.save(cp);
        } else if (user.getRole() == Role.ASSISTANT) {
            User finalUser = user;
            AssistantProfile ap = assistantProfileRepository.findByUserId(user.getId())
                    .orElseGet(() -> {
                        AssistantProfile created = new AssistantProfile();
                        created.setUser(finalUser);
                        created.setEmail(finalUser.getEmail());
                        return created;
                    });
            ap.setFullName(user.getFullName());
            ap.setPhone(user.getPhone());
            if (req.getAddress() != null) ap.setAddress(req.getAddress());
            if (req.getSkills() != null) ap.setSkills(req.getSkills());
            if (req.getExperience() != null) ap.setExperience(req.getExperience());
            if (req.getLanguages() != null) ap.setLanguages(req.getLanguages());
            if (req.getAvailability() != null) ap.setAvailability(req.getAvailability());
            if (StringUtils.hasText(req.getProfilePhotoUrl())) ap.setProfilePhotoUrl(req.getProfilePhotoUrl());
            assistantProfileRepository.save(ap);
        }

        activityLogService.log(user, "PROFILE_UPDATED", "User", user.getId(), "Updated profile details.");
        return buildUserProfileDto(user);
    }

    @Transactional
    public void changePassword(Long userId, ChangePasswordRequest req) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "User not found."));

        if (!passwordEncoder.matches(req.getCurrentPassword(), user.getPasswordHash())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Current password is incorrect.");
        }

        if (req.getCurrentPassword().equals(req.getNewPassword())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "New password must be different from current password.");
        }

        user.setPasswordHash(passwordEncoder.encode(req.getNewPassword()));
        userRepository.save(user);

        activityLogService.log(user, "PASSWORD_CHANGED", "User", user.getId(), "User changed account password.");
    }

    @Transactional(readOnly = true)
    public UserProfileDto buildUserProfileDto(User user) {
        UserProfileDto dto = new UserProfileDto();
        dto.setId(user.getId());
        dto.setFullName(user.getFullName());
        dto.setEmail(user.getEmail());
        dto.setPhone(user.getPhone());
        dto.setRole(user.getRole().name());
        dto.setAddress(user.getAddress());
        dto.setProfilePhotoUrl(user.getProfilePhotoUrl());
        dto.setSuspended(user.isSuspended());
        dto.setCreatedAt(user.getCreatedAt());

        if (user.getRole() == Role.CITIZEN) {
            citizenProfileRepository.findByUserId(user.getId()).ifPresent(cp -> {
                dto.setAge(cp.getAge());
                dto.setEmergencyContactName(cp.getEmergencyContactName());
                dto.setEmergencyContactPhone(cp.getEmergencyContactPhone());
                dto.setPreferredLanguage(cp.getPreferredLanguage());
                dto.setAccessibilityNotes(cp.getAccessibilityNotes());
                if (!StringUtils.hasText(dto.getAddress())) {
                    dto.setAddress(cp.getAddress());
                }
            });
        } else if (user.getRole() == Role.ASSISTANT) {
            assistantProfileRepository.findByUserId(user.getId()).ifPresent(ap -> {
                dto.setAssistantProfileId(ap.getId());
                dto.setSkills(ap.getSkills());
                dto.setExperience(ap.getExperience());
                dto.setLanguages(ap.getLanguages());
                dto.setAvailability(ap.getAvailability());
                dto.setAvailable(ap.isAvailable());
                dto.setVerificationStatus(ap.getVerificationStatus().name());
                dto.setAdminRemarks(ap.getAdminRemarks());
                dto.setAverageRating(ap.getAverageRating());
                dto.setTotalCompletedServices(ap.getTotalCompletedServices());
                dto.setTotalEarnings(ap.getTotalEarnings());
                if (!StringUtils.hasText(dto.getAddress())) {
                    dto.setAddress(ap.getAddress());
                }
                if (!StringUtils.hasText(dto.getProfilePhotoUrl())) {
                    dto.setProfilePhotoUrl(ap.getProfilePhotoUrl());
                }
            });
        }

        return dto;
    }
}
