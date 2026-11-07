package com.quickhelp.service;

import com.quickhelp.dto.ReviewDto;
import com.quickhelp.dto.ReviewRequest;
import com.quickhelp.entity.*;
import com.quickhelp.exception.ApiException;
import com.quickhelp.repository.AssistantProfileRepository;
import com.quickhelp.repository.BookingRepository;
import com.quickhelp.repository.ReviewRepository;
import com.quickhelp.repository.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.stream.Collectors;

@Service
public class ReviewService {

    private final ReviewRepository reviewRepository;
    private final BookingRepository bookingRepository;
    private final UserRepository userRepository;
    private final AssistantProfileRepository assistantProfileRepository;
    private final ActivityLogService activityLogService;

    public ReviewService(
            ReviewRepository reviewRepository,
            BookingRepository bookingRepository,
            UserRepository userRepository,
            AssistantProfileRepository assistantProfileRepository,
            ActivityLogService activityLogService) {
        this.reviewRepository = reviewRepository;
        this.bookingRepository = bookingRepository;
        this.userRepository = userRepository;
        this.assistantProfileRepository = assistantProfileRepository;
        this.activityLogService = activityLogService;
    }

    @Transactional
    public ReviewDto submitReview(Long citizenUserId, ReviewRequest req) {
        User citizen = userRepository.findById(citizenUserId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "User not found."));

        if (citizen.getRole() != Role.CITIZEN) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Only Citizen accounts can submit service reviews.");
        }

        Booking booking = bookingRepository.findById(req.getBookingId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Booking not found."));

        if (!booking.getCitizen().getId().equals(citizen.getId())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "You can only review your own bookings.");
        }

        if (booking.getStatus() != BookingStatus.COMPLETED) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "Only COMPLETED bookings can be reviewed. Current booking status: " + booking.getStatus());
        }

        if (reviewRepository.existsByBookingId(booking.getId())) {
            throw new ApiException(HttpStatus.CONFLICT,
                    "A review has already been submitted for this booking.");
        }

        if (req.getRating() == null || req.getRating() < 1 || req.getRating() > 5) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Rating must be between 1 and 5 stars.");
        }

        User assistant = booking.getAssistant();
        if (assistant == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Booking does not have an assigned assistant.");
        }

        Review review = new Review();
        review.setBooking(booking);
        review.setCitizen(citizen);
        review.setAssistant(assistant);
        review.setRating(req.getRating());
        review.setFeedback(req.getFeedback().trim());
        boolean isComplaint = req.isComplaint() || req.getRating() <= 2;
        review.setComplaint(isComplaint);
        review.setComplaintStatus(isComplaint ? "OPEN" : "NONE");
        review = reviewRepository.save(review);

        // Recalculate assistant's average rating
        List<Review> assistantReviews = reviewRepository.findByAssistantIdOrderByCreatedAtDesc(assistant.getId());
        double avg = assistantReviews.stream()
                .mapToInt(Review::getRating)
                .average()
                .orElse(req.getRating().doubleValue());
        double roundedAvg = Math.round(avg * 10.0) / 10.0;

        assistantProfileRepository.findByUserId(assistant.getId()).ifPresent(ap -> {
            ap.setAverageRating(roundedAvg);
            assistantProfileRepository.save(ap);
        });

        activityLogService.log(citizen, "REVIEW_SUBMITTED", "Review", review.getId(),
                "Submitted " + req.getRating() + "-star review for booking " + booking.getBookingCode());

        return toDto(review);
    }

    @Transactional(readOnly = true)
    public List<ReviewDto> getMyReviews(Long userId, Role role) {
        if (role == Role.ASSISTANT) {
            return reviewRepository.findByAssistantIdOrderByCreatedAtDesc(userId)
                    .stream().map(this::toDto).collect(Collectors.toList());
        }
        return reviewRepository.findByCitizenIdOrderByCreatedAtDesc(userId)
                .stream().map(this::toDto).collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<ReviewDto> getPublicReviews() {
        return reviewRepository.findAllByOrderByCreatedAtDesc()
                .stream()
                .filter(r -> r.getRating() >= 4)
                .limit(6)
                .map(this::toDto)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<ReviewDto> getAllReviews() {
        return reviewRepository.findAllByOrderByCreatedAtDesc()
                .stream().map(this::toDto).collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<ReviewDto> getComplaints() {
        return reviewRepository.findByComplaintTrueOrderByCreatedAtDesc()
                .stream().map(this::toDto).collect(Collectors.toList());
    }

    @Transactional
    public ReviewDto resolveComplaint(Long reviewId, String adminResponse, User admin) {
        Review review = reviewRepository.findById(reviewId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Review/Complaint not found."));
        review.setComplaintStatus("RESOLVED");
        review.setAdminResponse(StringUtils.hasText(adminResponse)
                ? adminResponse.trim() : "Reviewed and resolved by Quick Help Administration.");
        review = reviewRepository.save(review);

        activityLogService.log(admin, "COMPLAINT_RESOLVED", "Review", review.getId(),
                "Resolved complaint on booking " + review.getBooking().getBookingCode());

        return toDto(review);
    }

    public ReviewDto toDto(Review r) {
        ReviewDto dto = new ReviewDto();
        dto.setId(r.getId());
        if (r.getBooking() != null) {
            dto.setBookingId(r.getBooking().getId());
            dto.setBookingCode(r.getBooking().getBookingCode());
            if (r.getBooking().getServiceCategory() != null) {
                dto.setServiceCategoryName(r.getBooking().getServiceCategory().getName());
            }
        }
        if (r.getCitizen() != null) {
            dto.setCitizenId(r.getCitizen().getId());
            dto.setCitizenName(r.getCitizen().getFullName());
        }
        if (r.getAssistant() != null) {
            dto.setAssistantId(r.getAssistant().getId());
            dto.setAssistantName(r.getAssistant().getFullName());
        }
        dto.setRating(r.getRating());
        dto.setFeedback(r.getFeedback());
        dto.setComplaint(r.isComplaint());
        dto.setComplaintStatus(r.getComplaintStatus());
        dto.setAdminResponse(r.getAdminResponse());
        dto.setCreatedAt(r.getCreatedAt());
        return dto;
    }
}
