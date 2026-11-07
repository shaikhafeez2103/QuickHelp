package com.quickhelp.service;

import com.quickhelp.dto.BookingActionRequest;
import com.quickhelp.dto.BookingDto;
import com.quickhelp.dto.CreateBookingRequest;
import com.quickhelp.entity.*;
import com.quickhelp.exception.ApiException;
import com.quickhelp.repository.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class BookingService {

    private final BookingRepository bookingRepository;
    private final UserRepository userRepository;
    private final CitizenProfileRepository citizenProfileRepository;
    private final AssistantProfileRepository assistantProfileRepository;
    private final ServiceCategoryRepository serviceCategoryRepository;
    private final PaymentRepository paymentRepository;
    private final ReviewRepository reviewRepository;
    private final NotificationService notificationService;
    private final ActivityLogService activityLogService;

    public BookingService(
            BookingRepository bookingRepository,
            UserRepository userRepository,
            CitizenProfileRepository citizenProfileRepository,
            AssistantProfileRepository assistantProfileRepository,
            ServiceCategoryRepository serviceCategoryRepository,
            PaymentRepository paymentRepository,
            ReviewRepository reviewRepository,
            NotificationService notificationService,
            ActivityLogService activityLogService) {
        this.bookingRepository = bookingRepository;
        this.userRepository = userRepository;
        this.citizenProfileRepository = citizenProfileRepository;
        this.assistantProfileRepository = assistantProfileRepository;
        this.serviceCategoryRepository = serviceCategoryRepository;
        this.paymentRepository = paymentRepository;
        this.reviewRepository = reviewRepository;
        this.notificationService = notificationService;
        this.activityLogService = activityLogService;
    }

    @Transactional
    public BookingDto createBooking(Long citizenUserId, CreateBookingRequest req) {
        User citizen = userRepository.findById(citizenUserId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Citizen account not found."));

        if (citizen.getRole() != Role.CITIZEN) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Only Citizen accounts can book assistance services.");
        }

        ServiceCategory category = serviceCategoryRepository.findById(req.getServiceCategoryId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Selected service category not found."));

        if (!category.isActive()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Selected service category is currently inactive.");
        }

        LocalDate date;
        LocalTime time;
        try {
            date = LocalDate.parse(req.getBookingDate().trim());
            time = LocalTime.parse(req.getBookingTime().trim());
        } catch (DateTimeParseException ex) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid booking date or time format. Expected YYYY-MM-DD and HH:mm.");
        }

        if (date.isBefore(LocalDate.now())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Booking date cannot be in the past.");
        }

        int duration = req.getDurationHours() != null ? req.getDurationHours() : 1;
        if (duration < 1 || duration > 8) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Booking duration must be between 1 and 8 hours.");
        }

        // Prevent Citizen double booking in overlapping time slots
        List<Booking> citizenActiveOnDate = bookingRepository.findByCitizenIdAndBookingDateAndStatusIn(
                citizen.getId(),
                date,
                Set.of(BookingStatus.PENDING, BookingStatus.ACCEPTED, BookingStatus.IN_PROGRESS)
        );
        for (Booking existing : citizenActiveOnDate) {
            if (isOverlapping(time, duration, existing.getBookingTime(), existing.getDurationHours())) {
                throw new ApiException(HttpStatus.CONFLICT,
                        "Double booking prevented: You already have an active booking (" + existing.getBookingCode()
                                + ") during this time slot on " + date + ".");
            }
        }

        User preferredAssistant = null;
        if (req.getPreferredAssistantId() != null) {
            preferredAssistant = userRepository.findById(req.getPreferredAssistantId())
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Preferred assistant not found."));
            if (preferredAssistant.getRole() != Role.ASSISTANT || preferredAssistant.isSuspended()) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Selected assistant is not eligible.");
            }
            AssistantProfile ap = assistantProfileRepository.findByUserId(preferredAssistant.getId())
                    .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "Assistant profile not found."));
            if (ap.getVerificationStatus() != ApplicationStatus.APPROVED) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Selected assistant is not yet approved by Admin.");
            }
            if (!ap.isAvailable()) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Selected assistant is currently marked as unavailable.");
            }
            // Check assistant conflict
            List<Booking> assistantActive = bookingRepository.findByAssistantIdAndBookingDateAndStatusIn(
                    preferredAssistant.getId(),
                    date,
                    Set.of(BookingStatus.ACCEPTED, BookingStatus.IN_PROGRESS)
            );
            for (Booking existing : assistantActive) {
                if (isOverlapping(time, duration, existing.getBookingTime(), existing.getDurationHours())) {
                    throw new ApiException(HttpStatus.CONFLICT,
                            "Selected assistant already has a conflicting booking during this time slot.");
                }
            }
        }

        BigDecimal hourlyRate = category.getHourlyRate() != null ? category.getHourlyRate() : new BigDecimal("60.00");
        BigDecimal totalAmount = hourlyRate.multiply(BigDecimal.valueOf(duration));

        Booking booking = new Booking();
        booking.setBookingCode("QH-" + LocalDate.now().getYear() + "-" + (1000 + bookingRepository.count() + 1));
        booking.setCitizen(citizen);
        booking.setAssistant(preferredAssistant);
        booking.setServiceCategory(category);
        booking.setSubService(StringUtils.hasText(req.getSubService()) ? req.getSubService().trim() : category.getName());
        booking.setServiceDescription(req.getServiceDescription().trim());
        booking.setBookingDate(date);
        booking.setBookingTime(time);
        booking.setDurationHours(duration);
        booking.setLocation(req.getLocation().trim());
        booking.setInstructions(req.getInstructions());
        booking.setHourlyRate(hourlyRate);
        booking.setTotalAmount(totalAmount);
        booking.setStatus(BookingStatus.PENDING);

        booking = bookingRepository.save(booking);

        // Create initial Payment tracking record
        Payment payment = new Payment();
        payment.setBooking(booking);
        payment.setAmount(totalAmount);
        payment.setPaymentMethod(StringUtils.hasText(req.getPaymentMethod()) ? req.getPaymentMethod().trim() : "CASH_AFTER_SERVICE");
        payment.setTransactionReference("TXN-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase());
        payment.setStatus(PaymentStatus.PENDING);
        payment.setNotes("Estimated service charge: " + duration + " hr(s) × ₹" + hourlyRate + "/hr = ₹" + totalAmount);
        paymentRepository.save(payment);

        // Notify Citizen
        notificationService.createNotification(
                citizen,
                "Booking Created (" + booking.getBookingCode() + ")",
                "Your request for " + category.getName() + " on " + date + " at " + time
                        + " (Total: ₹" + totalAmount + ") has been submitted.",
                NotificationType.BOOKING_CREATED,
                booking.getId()
        );

        // Notify preferred Assistant or all approved available assistants
        if (preferredAssistant != null) {
            notificationService.createNotification(
                    preferredAssistant,
                    "New Booking Request (" + booking.getBookingCode() + ")",
                    citizen.getFullName() + " requested " + category.getName() + " on " + date + " at " + time
                            + " at " + booking.getLocation() + ".",
                    NotificationType.BOOKING_CREATED,
                    booking.getId()
            );
        } else {
            List<AssistantProfile> approved = assistantProfileRepository
                    .findByVerificationStatusAndAvailableTrueOrderByAverageRatingDesc(ApplicationStatus.APPROVED);
            for (AssistantProfile ap : approved) {
                if (!ap.getUser().isSuspended()) {
                    notificationService.createNotification(
                            ap.getUser(),
                            "New Open Booking Request (" + booking.getBookingCode() + ")",
                            citizen.getFullName() + " requested " + category.getName() + " on " + date + " at " + time + ".",
                            NotificationType.BOOKING_CREATED,
                            booking.getId()
                    );
                }
            }
        }

        activityLogService.log(citizen, "BOOKING_CREATED", "Booking", booking.getId(),
                "Created booking " + booking.getBookingCode() + " for " + category.getName() + " (₹" + totalAmount + ")");

        return toDto(booking);
    }

    @Transactional
    public BookingDto acceptBooking(Long bookingId, Long assistantUserId) {
        User assistant = userRepository.findById(assistantUserId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Assistant user not found."));

        if (assistant.getRole() != Role.ASSISTANT) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Only Assistant accounts can accept bookings.");
        }

        AssistantProfile profile = assistantProfileRepository.findByUserId(assistant.getId())
                .orElseThrow(() -> new ApiException(HttpStatus.FORBIDDEN, "Assistant profile not found."));

        if (profile.getVerificationStatus() != ApplicationStatus.APPROVED) {
            throw new ApiException(HttpStatus.FORBIDDEN,
                    "Only Admin-approved assistants are allowed to accept bookings. Current status: " + profile.getVerificationStatus());
        }

        Booking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Booking not found."));

        if (booking.getStatus() != BookingStatus.PENDING) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "Cannot accept booking in status " + booking.getStatus() + ". Only PENDING bookings can be accepted.");
        }

        if (booking.getAssistant() != null && !booking.getAssistant().getId().equals(assistant.getId())) {
            throw new ApiException(HttpStatus.FORBIDDEN,
                    "This booking is specifically assigned to another assistant.");
        }

        // Prevent Assistant from accepting conflicting bookings
        List<Booking> assistantActiveOnDate = bookingRepository.findByAssistantIdAndBookingDateAndStatusIn(
                assistant.getId(),
                booking.getBookingDate(),
                Set.of(BookingStatus.ACCEPTED, BookingStatus.IN_PROGRESS)
        );
        for (Booking existing : assistantActiveOnDate) {
            if (!existing.getId().equals(booking.getId()) &&
                    isOverlapping(booking.getBookingTime(), booking.getDurationHours(),
                            existing.getBookingTime(), existing.getDurationHours())) {
                throw new ApiException(HttpStatus.CONFLICT,
                        "Schedule conflict: You already have an accepted/active booking (" + existing.getBookingCode()
                                + ") during this time window.");
            }
        }

        booking.setAssistant(assistant);
        booking.setStatus(BookingStatus.ACCEPTED);
        booking.setAcceptedAt(LocalDateTime.now());
        booking = bookingRepository.save(booking);

        notificationService.createNotification(
                booking.getCitizen(),
                "Booking Accepted (" + booking.getBookingCode() + ")",
                "Assistant " + assistant.getFullName() + " (" + assistant.getPhone() + ") has accepted your booking for "
                        + booking.getServiceCategory().getName() + " on " + booking.getBookingDate() + " at " + booking.getBookingTime() + ".",
                NotificationType.BOOKING_ACCEPTED,
                booking.getId()
        );

        activityLogService.log(assistant, "BOOKING_ACCEPTED", "Booking", booking.getId(),
                "Assistant " + assistant.getEmail() + " accepted booking " + booking.getBookingCode());

        return toDto(booking);
    }

    @Transactional
    public BookingDto rejectBooking(Long bookingId, Long assistantUserId, BookingActionRequest req) {
        User assistant = userRepository.findById(assistantUserId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Assistant user not found."));

        if (assistant.getRole() != Role.ASSISTANT) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Only Assistant accounts can reject bookings.");
        }

        AssistantProfile profile = assistantProfileRepository.findByUserId(assistant.getId())
                .orElseThrow(() -> new ApiException(HttpStatus.FORBIDDEN, "Assistant profile not found."));

        if (profile.getVerificationStatus() != ApplicationStatus.APPROVED) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Only approved assistants can manage booking requests.");
        }

        Booking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Booking not found."));

        if (booking.getStatus() != BookingStatus.PENDING) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "Only PENDING bookings can be rejected. Current status: " + booking.getStatus());
        }

        if (booking.getAssistant() != null && !booking.getAssistant().getId().equals(assistant.getId())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "You cannot reject a booking assigned to another assistant.");
        }

        booking.setAssistant(assistant);
        booking.setStatus(BookingStatus.REJECTED);
        String reason = (req != null && StringUtils.hasText(req.getReason()))
                ? req.getReason().trim() : "Assistant unavailable for requested slot.";
        booking.setRejectionReason(reason);
        booking = bookingRepository.save(booking);

        notificationService.createNotification(
                booking.getCitizen(),
                "Booking Request Declined (" + booking.getBookingCode() + ")",
                "Your booking request for " + booking.getServiceCategory().getName() + " could not be accepted. Reason: " + reason,
                NotificationType.BOOKING_REJECTED,
                booking.getId()
        );

        activityLogService.log(assistant, "BOOKING_REJECTED", "Booking", booking.getId(),
                "Assistant " + assistant.getEmail() + " rejected booking " + booking.getBookingCode());

        return toDto(booking);
    }

    @Transactional
    public BookingDto startService(Long bookingId, Long assistantUserId) {
        User assistant = userRepository.findById(assistantUserId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Assistant user not found."));

        Booking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Booking not found."));

        if (booking.getAssistant() == null || !booking.getAssistant().getId().equals(assistant.getId())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "You are not the assigned assistant for this booking.");
        }

        if (booking.getStatus() != BookingStatus.ACCEPTED) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "Cannot start service from status " + booking.getStatus() + ". Booking must be ACCEPTED first.");
        }

        booking.setStatus(BookingStatus.IN_PROGRESS);
        booking.setStartedAt(LocalDateTime.now());
        booking = bookingRepository.save(booking);

        notificationService.createNotification(
                booking.getCitizen(),
                "Assistance Service Started (" + booking.getBookingCode() + ")",
                "Assistant " + assistant.getFullName() + " has started your " + booking.getServiceCategory().getName() + " session.",
                NotificationType.SERVICE_STARTED,
                booking.getId()
        );

        activityLogService.log(assistant, "SERVICE_STARTED", "Booking", booking.getId(),
                "Started service for booking " + booking.getBookingCode());

        return toDto(booking);
    }

    @Transactional
    public BookingDto completeService(Long bookingId, Long assistantUserId) {
        User assistant = userRepository.findById(assistantUserId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Assistant user not found."));

        Booking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Booking not found."));

        if (booking.getAssistant() == null || !booking.getAssistant().getId().equals(assistant.getId())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "You are not the assigned assistant for this booking.");
        }

        if (booking.getStatus() != BookingStatus.IN_PROGRESS) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "Cannot complete service from status " + booking.getStatus() + ". Service must be IN_PROGRESS.");
        }

        booking.setStatus(BookingStatus.COMPLETED);
        booking.setCompletedAt(LocalDateTime.now());
        Booking finalBooking = bookingRepository.save(booking);
        booking = finalBooking;

        // Update Payment record to PAID
        Payment payment = paymentRepository.findByBookingId(finalBooking.getId()).orElseGet(() -> {
            Payment p = new Payment();
            p.setBooking(finalBooking);
            p.setAmount(finalBooking.getTotalAmount());
            p.setPaymentMethod("CASH_AFTER_SERVICE");
            p.setTransactionReference("TXN-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase());
            return p;
        });
        payment.setStatus(PaymentStatus.PAID);
        payment.setPaymentTimestamp(LocalDateTime.now());
        paymentRepository.save(payment);

        // Update Assistant earnings and completed services count
        assistantProfileRepository.findByUserId(assistant.getId()).ifPresent(ap -> {
            ap.setTotalCompletedServices((ap.getTotalCompletedServices() != null ? ap.getTotalCompletedServices() : 0) + 1);
            BigDecimal currentEarnings = ap.getTotalEarnings() != null ? ap.getTotalEarnings() : BigDecimal.ZERO;
            ap.setTotalEarnings(currentEarnings.add(finalBooking.getTotalAmount()));
            assistantProfileRepository.save(ap);
        });

        notificationService.createNotification(
                booking.getCitizen(),
                "Service Completed (" + booking.getBookingCode() + ")",
                "Your " + booking.getServiceCategory().getName() + " session with " + assistant.getFullName()
                        + " is now complete. Total charge: ₹" + booking.getTotalAmount() + ". Please rate your experience!",
                NotificationType.SERVICE_COMPLETED,
                booking.getId()
        );

        activityLogService.log(assistant, "SERVICE_COMPLETED", "Booking", booking.getId(),
                "Completed service for booking " + booking.getBookingCode() + " (₹" + booking.getTotalAmount() + ")");

        return toDto(booking);
    }

    @Transactional
    public BookingDto cancelBooking(Long bookingId, Long currentUserId, BookingActionRequest req) {
        User currentUser = userRepository.findById(currentUserId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "User not found."));

        Booking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Booking not found."));

        boolean isOwnerCitizen = booking.getCitizen().getId().equals(currentUser.getId());
        boolean isAdmin = currentUser.getRole() == Role.ADMIN;

        if (!isOwnerCitizen && !isAdmin) {
            throw new ApiException(HttpStatus.FORBIDDEN, "You are not authorized to cancel this booking.");
        }

        if (booking.getStatus() != BookingStatus.PENDING && booking.getStatus() != BookingStatus.ACCEPTED) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "Booking in status " + booking.getStatus() + " cannot be cancelled. Only PENDING or ACCEPTED bookings are eligible for cancellation.");
        }

        booking.setStatus(BookingStatus.CANCELLED);
        booking.setCancelledAt(LocalDateTime.now());
        String reason = (req != null && StringUtils.hasText(req.getReason()))
                ? req.getReason().trim() : "Cancelled by " + currentUser.getRole().name().toLowerCase() + ".";
        booking.setCancellationReason(reason);
        booking = bookingRepository.save(booking);

        notificationService.createNotification(
                booking.getCitizen(),
                "Booking Cancelled (" + booking.getBookingCode() + ")",
                "Booking " + booking.getBookingCode() + " for " + booking.getServiceCategory().getName()
                        + " has been cancelled. Reason: " + reason,
                NotificationType.BOOKING_CANCELLED,
                booking.getId()
        );

        if (booking.getAssistant() != null) {
            notificationService.createNotification(
                    booking.getAssistant(),
                    "Booking Cancelled (" + booking.getBookingCode() + ")",
                    "Citizen booking " + booking.getBookingCode() + " on " + booking.getBookingDate()
                            + " has been cancelled. Reason: " + reason,
                    NotificationType.BOOKING_CANCELLED,
                    booking.getId()
            );
        }

        activityLogService.log(currentUser, "BOOKING_CANCELLED", "Booking", booking.getId(),
                "Cancelled booking " + booking.getBookingCode() + ". Reason: " + reason);

        return toDto(booking);
    }

    @Transactional(readOnly = true)
    public BookingDto getBookingDetails(Long bookingId, Long currentUserId) {
        User currentUser = userRepository.findById(currentUserId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "User not found."));

        Booking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Booking not found."));

        if (currentUser.getRole() == Role.CITIZEN) {
            if (!booking.getCitizen().getId().equals(currentUser.getId())) {
                throw new ApiException(HttpStatus.FORBIDDEN, "Access denied: You can only view your own bookings.");
            }
        } else if (currentUser.getRole() == Role.ASSISTANT) {
            boolean isAssignedToMe = booking.getAssistant() != null
                    && booking.getAssistant().getId().equals(currentUser.getId());
            boolean isOpenPending = booking.getStatus() == BookingStatus.PENDING && booking.getAssistant() == null;
            if (!isAssignedToMe && !isOpenPending) {
                throw new ApiException(HttpStatus.FORBIDDEN, "Access denied: You cannot access an unrelated booking.");
            }
        }

        return toDto(booking);
    }

    @Transactional(readOnly = true)
    public List<BookingDto> getCitizenBookings(Long citizenId) {
        User user = userRepository.findById(citizenId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "User not found."));
        if (user.getRole() != Role.CITIZEN && user.getRole() != Role.ADMIN) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Only Citizen accounts can access citizen booking lists.");
        }
        return bookingRepository.findByCitizenIdOrderByCreatedAtDesc(citizenId)
                .stream()
                .map(this::toDto)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<BookingDto> getAssistantBookings(Long assistantUserId) {
        User user = userRepository.findById(assistantUserId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "User not found."));
        if (user.getRole() != Role.ASSISTANT && user.getRole() != Role.ADMIN) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Only Assistant accounts can access assistant booking queues.");
        }
        // Returns bookings assigned to this assistant PLUS open pending requests (if assistant is APPROVED)
        AssistantProfile ap = assistantProfileRepository.findByUserId(assistantUserId).orElse(null);
        boolean isApproved = ap != null && ap.getVerificationStatus() == ApplicationStatus.APPROVED;

        List<Booking> all = bookingRepository.findAllByOrderByCreatedAtDesc();
        return all.stream()
                .filter(b -> {
                    boolean assignedToMe = b.getAssistant() != null && b.getAssistant().getId().equals(assistantUserId);
                    boolean openPending = isApproved && b.getStatus() == BookingStatus.PENDING && b.getAssistant() == null;
                    return assignedToMe || openPending;
                })
                .map(this::toDto)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<BookingDto> getAllBookingsForAdmin() {
        return bookingRepository.findAllByOrderByCreatedAtDesc()
                .stream()
                .map(this::toDto)
                .collect(Collectors.toList());
    }

    public boolean isOverlapping(LocalTime startA, int durationHoursA, LocalTime startB, int durationHoursB) {
        int aStart = startA.getHour() * 60 + startA.getMinute();
        int aEnd = aStart + durationHoursA * 60;
        int bStart = startB.getHour() * 60 + startB.getMinute();
        int bEnd = bStart + durationHoursB * 60;
        return aStart < bEnd && bStart < aEnd;
    }

    public BookingDto toDto(Booking b) {
        BookingDto dto = new BookingDto();
        dto.setId(b.getId());
        dto.setBookingCode(b.getBookingCode());

        if (b.getCitizen() != null) {
            dto.setCitizenId(b.getCitizen().getId());
            dto.setCitizenName(b.getCitizen().getFullName());
            dto.setCitizenEmail(b.getCitizen().getEmail());
            dto.setCitizenPhone(b.getCitizen().getPhone());
            citizenProfileRepository.findByUserId(b.getCitizen().getId())
                    .ifPresent(cp -> dto.setCitizenAccessibilityNotes(cp.getAccessibilityNotes()));
        }

        if (b.getAssistant() != null) {
            dto.setAssistantId(b.getAssistant().getId());
            dto.setAssistantName(b.getAssistant().getFullName());
            dto.setAssistantEmail(b.getAssistant().getEmail());
            dto.setAssistantPhone(b.getAssistant().getPhone());
            assistantProfileRepository.findByUserId(b.getAssistant().getId())
                    .ifPresent(ap -> dto.setAssistantRating(ap.getAverageRating()));
        }

        if (b.getServiceCategory() != null) {
            dto.setServiceCategoryId(b.getServiceCategory().getId());
            dto.setServiceCategoryCode(b.getServiceCategory().getCode());
            dto.setServiceCategoryName(b.getServiceCategory().getName());
            dto.setSafetyNotice(b.getServiceCategory().getSafetyNotice());
        }

        dto.setSubService(b.getSubService());
        dto.setServiceDescription(b.getServiceDescription());
        dto.setBookingDate(b.getBookingDate());
        dto.setBookingTime(b.getBookingTime());
        dto.setDurationHours(b.getDurationHours());
        dto.setLocation(b.getLocation());
        dto.setInstructions(b.getInstructions());
        dto.setHourlyRate(b.getHourlyRate());
        dto.setTotalAmount(b.getTotalAmount());
        dto.setStatus(b.getStatus().name());
        dto.setCancellationReason(b.getCancellationReason());
        dto.setRejectionReason(b.getRejectionReason());
        dto.setCreatedAt(b.getCreatedAt());
        dto.setAcceptedAt(b.getAcceptedAt());
        dto.setStartedAt(b.getStartedAt());
        dto.setCompletedAt(b.getCompletedAt());
        dto.setCancelledAt(b.getCancelledAt());

        paymentRepository.findByBookingId(b.getId()).ifPresent(p -> {
            dto.setPaymentId(p.getId());
            dto.setPaymentStatus(p.getStatus().name());
            dto.setPaymentMethod(p.getPaymentMethod());
            dto.setTransactionReference(p.getTransactionReference());
        });

        reviewRepository.findByBookingId(b.getId()).ifPresent(r -> {
            dto.setHasReview(true);
            dto.setReviewId(r.getId());
            dto.setReviewRating(r.getRating());
            dto.setReviewFeedback(r.getFeedback());
        });

        return dto;
    }
}
