package com.quickhelp.service;

import com.quickhelp.dto.AdminDashboardStatsDto;
import com.quickhelp.dto.UserProfileDto;
import com.quickhelp.entity.*;
import com.quickhelp.exception.ApiException;
import com.quickhelp.repository.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class AdminService {

    private final UserRepository userRepository;
    private final AssistantProfileRepository assistantProfileRepository;
    private final BookingRepository bookingRepository;
    private final ReviewRepository reviewRepository;
    private final ServiceCategoryService serviceCategoryService;
    private final AuthService authService;
    private final ActivityLogService activityLogService;

    public AdminService(
            UserRepository userRepository,
            AssistantProfileRepository assistantProfileRepository,
            BookingRepository bookingRepository,
            ReviewRepository reviewRepository,
            ServiceCategoryService serviceCategoryService,
            AuthService authService,
            ActivityLogService activityLogService) {
        this.userRepository = userRepository;
        this.assistantProfileRepository = assistantProfileRepository;
        this.bookingRepository = bookingRepository;
        this.reviewRepository = reviewRepository;
        this.serviceCategoryService = serviceCategoryService;
        this.authService = authService;
        this.activityLogService = activityLogService;
    }

    @Transactional(readOnly = true)
    public AdminDashboardStatsDto getDashboardStatistics() {
        AdminDashboardStatsDto stats = new AdminDashboardStatsDto();

        stats.setTotalCitizens(userRepository.countByRole(Role.CITIZEN));
        stats.setTotalAssistants(userRepository.countByRole(Role.ASSISTANT));
        stats.setApprovedAssistants(assistantProfileRepository.countByVerificationStatus(ApplicationStatus.APPROVED));
        stats.setPendingAssistantApplications(assistantProfileRepository.countByVerificationStatus(ApplicationStatus.PENDING));
        stats.setRejectedAssistantApplications(assistantProfileRepository.countByVerificationStatus(ApplicationStatus.REJECTED));

        stats.setTotalBookings(bookingRepository.count());
        stats.setPendingBookings(bookingRepository.countByStatus(BookingStatus.PENDING));
        stats.setAcceptedBookings(bookingRepository.countByStatus(BookingStatus.ACCEPTED));
        stats.setInProgressBookings(bookingRepository.countByStatus(BookingStatus.IN_PROGRESS));
        stats.setCompletedBookings(bookingRepository.countByStatus(BookingStatus.COMPLETED));
        stats.setCancelledBookings(bookingRepository.countByStatus(BookingStatus.CANCELLED));
        stats.setRejectedBookings(bookingRepository.countByStatus(BookingStatus.REJECTED));

        List<Booking> allBookings = bookingRepository.findAll();
        BigDecimal revenue = allBookings.stream()
                .filter(b -> b.getStatus() == BookingStatus.COMPLETED && b.getTotalAmount() != null)
                .map(Booking::getTotalAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        stats.setTotalRevenue(revenue);
        stats.setDefaultHourlyRate(serviceCategoryService.getDefaultHourlyRate());

        stats.setTotalReviews(reviewRepository.count());
        long openComplaints = reviewRepository.findByComplaintTrueOrderByCreatedAtDesc()
                .stream()
                .filter(r -> !"RESOLVED".equalsIgnoreCase(r.getComplaintStatus()))
                .count();
        stats.setOpenComplaints(openComplaints);

        Map<String, Long> byCategory = new LinkedHashMap<>();
        for (ServiceCategory sc : serviceCategoryService.getAllCategories()) {
            byCategory.put(sc.getName(), 0L);
        }
        for (Booking b : allBookings) {
            if (b.getServiceCategory() != null) {
                String catName = b.getServiceCategory().getName();
                byCategory.put(catName, byCategory.getOrDefault(catName, 0L) + 1L);
            }
        }
        stats.setBookingsByCategory(byCategory);

        Map<String, Long> byStatus = new LinkedHashMap<>();
        for (BookingStatus st : BookingStatus.values()) {
            byStatus.put(st.name(), bookingRepository.countByStatus(st));
        }
        stats.setBookingsByStatus(byStatus);

        return stats;
    }

    @Transactional(readOnly = true)
    public List<UserProfileDto> getAllUsers(Role roleFilter) {
        List<User> users = (roleFilter != null)
                ? userRepository.findByRoleOrderByCreatedAtDesc(roleFilter)
                : userRepository.findAll();
        return users.stream()
                .map(authService::buildUserProfileDto)
                .collect(Collectors.toList());
    }

    @Transactional
    public UserProfileDto setUserSuspension(Long targetUserId, boolean suspend, User admin) {
        User target = userRepository.findById(targetUserId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Target user not found."));

        if (target.getRole() == Role.ADMIN) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Admin accounts cannot be suspended.");
        }

        target.setSuspended(suspend);
        target = userRepository.save(target);

        activityLogService.log(admin, suspend ? "USER_SUSPENDED" : "USER_REACTIVATED",
                "User", target.getId(),
                (suspend ? "Suspended" : "Reactivated") + " user account: " + target.getEmail());

        return authService.buildUserProfileDto(target);
    }
}
