package com.quickhelp.controller;

import com.quickhelp.dto.*;
import com.quickhelp.entity.*;
import com.quickhelp.repository.UserRepository;
import com.quickhelp.security.CustomUserDetails;
import com.quickhelp.service.*;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/admin")
@PreAuthorize("hasRole('ADMIN')")
public class AdminController {

    private final AdminService adminService;
    private final AssistantService assistantService;
    private final ServiceCategoryService serviceCategoryService;
    private final BookingService bookingService;
    private final PaymentService paymentService;
    private final ReviewService reviewService;
    private final ActivityLogService activityLogService;
    private final UserRepository userRepository;

    public AdminController(
            AdminService adminService,
            AssistantService assistantService,
            ServiceCategoryService serviceCategoryService,
            BookingService bookingService,
            PaymentService paymentService,
            ReviewService reviewService,
            ActivityLogService activityLogService,
            UserRepository userRepository) {
        this.adminService = adminService;
        this.assistantService = assistantService;
        this.serviceCategoryService = serviceCategoryService;
        this.bookingService = bookingService;
        this.paymentService = paymentService;
        this.reviewService = reviewService;
        this.activityLogService = activityLogService;
        this.userRepository = userRepository;
    }

    @GetMapping("/dashboard")
    public ResponseEntity<AdminDashboardStatsDto> getDashboardStats() {
        return ResponseEntity.ok(adminService.getDashboardStatistics());
    }

    @GetMapping("/users")
    public ResponseEntity<List<UserProfileDto>> getUsers(@RequestParam(required = false) String role) {
        Role roleEnum = null;
        if (StringUtils.hasText(role)) {
            roleEnum = Role.valueOf(role.trim().toUpperCase());
        }
        return ResponseEntity.ok(adminService.getAllUsers(roleEnum));
    }

    @PutMapping("/users/{id}/suspend")
    public ResponseEntity<UserProfileDto> toggleUserSuspension(
            @PathVariable Long id,
            @RequestBody Map<String, Boolean> payload,
            @AuthenticationPrincipal CustomUserDetails currentUser) {
        boolean suspend = payload != null && Boolean.TRUE.equals(payload.get("suspended"));
        User admin = userRepository.findById(currentUser.getId()).orElse(null);
        return ResponseEntity.ok(adminService.setUserSuspension(id, suspend, admin));
    }

    @GetMapping("/assistants")
    public ResponseEntity<List<AssistantProfileDto>> getAllAssistants() {
        return ResponseEntity.ok(assistantService.getAllAssistants());
    }

    @PutMapping("/assistants/{id}/approve")
    public ResponseEntity<AssistantProfileDto> approveAssistant(
            @PathVariable Long id,
            @RequestBody(required = false) BookingActionRequest req,
            @AuthenticationPrincipal CustomUserDetails currentUser) {
        User admin = userRepository.findById(currentUser.getId()).orElse(null);
        String remarks = (req != null && req.getRemarks() != null) ? req.getRemarks() : "Verified and approved by Admin.";
        return ResponseEntity.ok(assistantService.reviewApplication(id, ApplicationStatus.APPROVED, remarks, admin));
    }

    @PutMapping("/assistants/{id}/reject")
    public ResponseEntity<AssistantProfileDto> rejectAssistant(
            @PathVariable Long id,
            @RequestBody(required = false) BookingActionRequest req,
            @AuthenticationPrincipal CustomUserDetails currentUser) {
        User admin = userRepository.findById(currentUser.getId()).orElse(null);
        String remarks = (req != null && req.getRemarks() != null) ? req.getRemarks() : "Application rejected after verification review.";
        return ResponseEntity.ok(assistantService.reviewApplication(id, ApplicationStatus.REJECTED, remarks, admin));
    }

    @GetMapping("/services")
    public ResponseEntity<List<ServiceCategory>> getAllServices() {
        return ResponseEntity.ok(serviceCategoryService.getAllCategories());
    }

    @PostMapping("/services")
    public ResponseEntity<ServiceCategory> createServiceCategory(
            @Valid @RequestBody ServiceCategoryRequest req,
            @AuthenticationPrincipal CustomUserDetails currentUser) {
        User admin = userRepository.findById(currentUser.getId()).orElse(null);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(serviceCategoryService.createCategory(req, admin));
    }

    @PutMapping("/services/{id}")
    public ResponseEntity<ServiceCategory> updateServiceCategory(
            @PathVariable Long id,
            @Valid @RequestBody ServiceCategoryRequest req,
            @AuthenticationPrincipal CustomUserDetails currentUser) {
        User admin = userRepository.findById(currentUser.getId()).orElse(null);
        return ResponseEntity.ok(serviceCategoryService.updateCategory(id, req, admin));
    }

    @PutMapping("/services/hourly-rate")
    public ResponseEntity<Map<String, Object>> updateGlobalHourlyRate(
            @RequestBody Map<String, Object> payload,
            @AuthenticationPrincipal CustomUserDetails currentUser) {
        BigDecimal rate = new BigDecimal(String.valueOf(payload.get("hourlyRate")));
        User admin = userRepository.findById(currentUser.getId()).orElse(null);
        serviceCategoryService.updateGlobalHourlyRate(rate, admin);
        return ResponseEntity.ok(Map.of(
                "success", true,
                "hourlyRate", rate,
                "message", "Global service charge updated to ₹" + rate + "/hour."
        ));
    }

    @GetMapping("/bookings")
    public ResponseEntity<List<BookingDto>> getAllBookings() {
        return ResponseEntity.ok(bookingService.getAllBookingsForAdmin());
    }

    @PutMapping("/bookings/{id}/cancel")
    public ResponseEntity<BookingDto> cancelBookingByAdmin(
            @PathVariable Long id,
            @RequestBody(required = false) BookingActionRequest req,
            @AuthenticationPrincipal CustomUserDetails currentUser) {
        return ResponseEntity.ok(bookingService.cancelBooking(id, currentUser.getId(), req));
    }

    @GetMapping("/payments")
    public ResponseEntity<List<Payment>> getAllPayments() {
        return ResponseEntity.ok(paymentService.getAllPayments());
    }

    @GetMapping("/reviews")
    public ResponseEntity<List<ReviewDto>> getAllReviews() {
        return ResponseEntity.ok(reviewService.getAllReviews());
    }

    @GetMapping("/complaints")
    public ResponseEntity<List<ReviewDto>> getComplaints() {
        return ResponseEntity.ok(reviewService.getComplaints());
    }

    @PutMapping("/complaints/{id}/resolve")
    public ResponseEntity<ReviewDto> resolveComplaint(
            @PathVariable Long id,
            @RequestBody(required = false) Map<String, String> payload,
            @AuthenticationPrincipal CustomUserDetails currentUser) {
        User admin = userRepository.findById(currentUser.getId()).orElse(null);
        String response = payload != null ? payload.get("adminResponse") : null;
        return ResponseEntity.ok(reviewService.resolveComplaint(id, response, admin));
    }

    @GetMapping("/activity-logs")
    public ResponseEntity<List<ActivityLog>> getActivityLogs() {
        return ResponseEntity.ok(activityLogService.getRecentLogs());
    }
}
