package com.quickhelp.service;

import com.quickhelp.dto.AssistantApplicationRequest;
import com.quickhelp.dto.AssistantProfileDto;
import com.quickhelp.entity.*;
import com.quickhelp.exception.ApiException;
import com.quickhelp.repository.AssistantProfileRepository;
import com.quickhelp.repository.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.stream.Collectors;

@Service
public class AssistantService {

    private final AssistantProfileRepository assistantProfileRepository;
    private final UserRepository userRepository;
    private final NotificationService notificationService;
    private final ActivityLogService activityLogService;

    public AssistantService(
            AssistantProfileRepository assistantProfileRepository,
            UserRepository userRepository,
            NotificationService notificationService,
            ActivityLogService activityLogService) {
        this.assistantProfileRepository = assistantProfileRepository;
        this.userRepository = userRepository;
        this.notificationService = notificationService;
        this.activityLogService = activityLogService;
    }

    @Transactional
    public AssistantProfileDto submitOrUpdateApplication(Long userId, AssistantApplicationRequest req) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "User not found."));

        if (user.getRole() == Role.ADMIN) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Admin accounts cannot submit assistant applications.");
        }

        // Upgrade Citizen to Assistant role if submitting an assistant application
        if (user.getRole() == Role.CITIZEN) {
            user.setRole(Role.ASSISTANT);
        }
        user.setFullName(req.getFullName().trim());
        user.setPhone(req.getPhone().trim());
        user.setAddress(req.getAddress().trim());
        if (StringUtils.hasText(req.getProfilePhotoUrl())) {
            user.setProfilePhotoUrl(req.getProfilePhotoUrl().trim());
        }
        user = userRepository.save(user);

        User finalUser = user;
        AssistantProfile profile = assistantProfileRepository.findByUserId(user.getId())
                .orElseGet(() -> {
                    AssistantProfile ap = new AssistantProfile();
                    ap.setUser(finalUser);
                    ap.setEmail(finalUser.getEmail());
                    ap.setVerificationStatus(ApplicationStatus.PENDING);
                    return ap;
                });

        profile.setFullName(req.getFullName().trim());
        profile.setEmail(user.getEmail());
        profile.setPhone(req.getPhone().trim());
        profile.setAddress(req.getAddress().trim());
        profile.setSkills(req.getSkills().trim());
        profile.setExperience(req.getExperience().trim());
        profile.setLanguages(req.getLanguages().trim());
        profile.setAvailability(req.getAvailability().trim());
        if (StringUtils.hasText(req.getProfilePhotoUrl())) {
            profile.setProfilePhotoUrl(req.getProfilePhotoUrl().trim());
        }
        // If previously rejected, re-application resets to PENDING
        if (profile.getVerificationStatus() == ApplicationStatus.REJECTED) {
            profile.setVerificationStatus(ApplicationStatus.PENDING);
            profile.setAdminRemarks("Re-submitted application pending review.");
        }

        profile = assistantProfileRepository.save(profile);

        activityLogService.log(user, "ASSISTANT_APPLICATION_SUBMITTED", "AssistantProfile", profile.getId(),
                "Submitted/updated assistant application for " + user.getEmail());

        return toDto(profile);
    }

    @Transactional(readOnly = true)
    public AssistantProfileDto getMyAssistantProfile(Long userId) {
        AssistantProfile profile = assistantProfileRepository.findByUserId(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Assistant application not found."));
        return toDto(profile);
    }

    @Transactional
    public AssistantProfileDto updateAvailability(Long userId, boolean available, String scheduleText) {
        AssistantProfile profile = assistantProfileRepository.findByUserId(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Assistant profile not found."));
        profile.setAvailable(available);
        if (StringUtils.hasText(scheduleText)) {
            profile.setAvailability(scheduleText.trim());
        }
        profile = assistantProfileRepository.save(profile);
        activityLogService.log(profile.getUser(), "ASSISTANT_AVAILABILITY_UPDATED", "AssistantProfile",
                profile.getId(), "Availability set to " + available + " (" + profile.getAvailability() + ")");
        return toDto(profile);
    }

    @Transactional(readOnly = true)
    public List<AssistantProfileDto> getApprovedAvailableAssistants() {
        return assistantProfileRepository
                .findByVerificationStatusAndAvailableTrueOrderByAverageRatingDesc(ApplicationStatus.APPROVED)
                .stream()
                .filter(ap -> !ap.getUser().isSuspended())
                .map(this::toDto)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<AssistantProfileDto> getAllAssistants() {
        return assistantProfileRepository.findAllByOrderByAppliedAtDesc()
                .stream()
                .map(this::toDto)
                .collect(Collectors.toList());
    }

    @Transactional
    public AssistantProfileDto reviewApplication(
            Long assistantProfileId, ApplicationStatus decision, String remarks, User admin) {
        if (decision != ApplicationStatus.APPROVED && decision != ApplicationStatus.REJECTED) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Decision must be APPROVED or REJECTED.");
        }
        AssistantProfile profile = assistantProfileRepository.findById(assistantProfileId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Assistant application not found."));

        profile.setVerificationStatus(decision);
        profile.setAdminRemarks(StringUtils.hasText(remarks) ? remarks.trim() :
                (decision == ApplicationStatus.APPROVED ? "Verified and approved by Admin." : "Application did not meet verification criteria."));
        profile.setReviewedAt(java.time.LocalDateTime.now());
        profile = assistantProfileRepository.save(profile);

        if (decision == ApplicationStatus.APPROVED) {
            notificationService.createNotification(
                    profile.getUser(),
                    "Assistant Application Approved!",
                    "Congratulations! Your Quick Help assistant application has been approved. You can now accept citizen booking requests.",
                    NotificationType.APPLICATION_APPROVED,
                    null
            );
        } else {
            notificationService.createNotification(
                    profile.getUser(),
                    "Assistant Application Status Update",
                    "Your assistant application was marked as REJECTED. Remarks: " + profile.getAdminRemarks(),
                    NotificationType.APPLICATION_REJECTED,
                    null
            );
        }

        activityLogService.log(admin, "ASSISTANT_APPLICATION_" + decision.name(), "AssistantProfile",
                profile.getId(), "Admin " + decision.name() + " assistant " + profile.getEmail());

        return toDto(profile);
    }

    public AssistantProfileDto toDto(AssistantProfile ap) {
        AssistantProfileDto dto = new AssistantProfileDto();
        dto.setId(ap.getId());
        dto.setUserId(ap.getUser().getId());
        dto.setFullName(ap.getFullName());
        dto.setEmail(ap.getEmail());
        dto.setPhone(ap.getPhone());
        dto.setAddress(ap.getAddress());
        dto.setSkills(ap.getSkills());
        dto.setExperience(ap.getExperience());
        dto.setLanguages(ap.getLanguages());
        dto.setAvailability(ap.getAvailability());
        dto.setAvailable(ap.isAvailable());
        dto.setProfilePhotoUrl(ap.getProfilePhotoUrl());
        dto.setVerificationStatus(ap.getVerificationStatus().name());
        dto.setAdminRemarks(ap.getAdminRemarks());
        dto.setAverageRating(ap.getAverageRating());
        dto.setTotalCompletedServices(ap.getTotalCompletedServices());
        dto.setTotalEarnings(ap.getTotalEarnings());
        dto.setUserSuspended(ap.getUser().isSuspended());
        dto.setAppliedAt(ap.getAppliedAt());
        dto.setReviewedAt(ap.getReviewedAt());
        return dto;
    }
}
