package com.quickhelp.service;

import com.quickhelp.entity.*;
import com.quickhelp.exception.ApiException;
import com.quickhelp.repository.BookingRepository;
import com.quickhelp.repository.PaymentRepository;
import com.quickhelp.repository.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Service
public class PaymentService {

    private final PaymentRepository paymentRepository;
    private final BookingRepository bookingRepository;
    private final UserRepository userRepository;
    private final ActivityLogService activityLogService;

    public PaymentService(
            PaymentRepository paymentRepository,
            BookingRepository bookingRepository,
            UserRepository userRepository,
            ActivityLogService activityLogService) {
        this.paymentRepository = paymentRepository;
        this.bookingRepository = bookingRepository;
        this.userRepository = userRepository;
        this.activityLogService = activityLogService;
    }

    @Transactional(readOnly = true)
    public Payment getPaymentByBookingId(Long bookingId, Long currentUserId) {
        User user = userRepository.findById(currentUserId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "User not found."));

        Booking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Booking not found."));

        boolean isCitizenOwner = booking.getCitizen().getId().equals(user.getId());
        boolean isAssignedAssistant = booking.getAssistant() != null
                && booking.getAssistant().getId().equals(user.getId());
        boolean isAdmin = user.getRole() == Role.ADMIN;

        if (!isCitizenOwner && !isAssignedAssistant && !isAdmin) {
            throw new ApiException(HttpStatus.FORBIDDEN, "You do not have permission to view payment details for this booking.");
        }

        return paymentRepository.findByBookingId(bookingId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Payment record not found for this booking."));
    }

    @Transactional
    public Payment recordOrUpdatePayment(
            Long bookingId, String paymentMethod, String statusStr, Long currentUserId) {
        User user = userRepository.findById(currentUserId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "User not found."));

        Booking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Booking not found."));

        boolean isCitizenOwner = booking.getCitizen().getId().equals(user.getId());
        boolean isAssignedAssistant = booking.getAssistant() != null
                && booking.getAssistant().getId().equals(user.getId());
        boolean isAdmin = user.getRole() == Role.ADMIN;

        if (!isCitizenOwner && !isAssignedAssistant && !isAdmin) {
            throw new ApiException(HttpStatus.FORBIDDEN, "You do not have permission to update payment for this booking.");
        }

        Payment payment = paymentRepository.findByBookingId(bookingId).orElseGet(() -> {
            Payment p = new Payment();
            p.setBooking(booking);
            p.setAmount(booking.getTotalAmount());
            p.setTransactionReference("TXN-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase());
            return p;
        });

        if (StringUtils.hasText(paymentMethod)) {
            payment.setPaymentMethod(paymentMethod.trim().toUpperCase());
        }
        if (StringUtils.hasText(statusStr)) {
            try {
                PaymentStatus newStatus = PaymentStatus.valueOf(statusStr.trim().toUpperCase());
                if (newStatus == PaymentStatus.REFUNDED && !isAdmin) {
                    throw new ApiException(HttpStatus.FORBIDDEN, "Only an Administrator can authorize a payment refund.");
                }
                if (newStatus == PaymentStatus.PAID &&
                        (booking.getStatus() == BookingStatus.CANCELLED || booking.getStatus() == BookingStatus.REJECTED)) {
                    throw new ApiException(HttpStatus.BAD_REQUEST, "Cannot mark payment as PAID for a cancelled or rejected booking.");
                }
                payment.setStatus(newStatus);
            } catch (IllegalArgumentException ex) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid payment status: " + statusStr);
            }
        }
        payment.setPaymentTimestamp(LocalDateTime.now());
        payment = paymentRepository.save(payment);

        activityLogService.log(user, "PAYMENT_UPDATED", "Payment", payment.getId(),
                "Updated payment for booking " + booking.getBookingCode() + " to " + payment.getStatus());

        return payment;
    }

    @Transactional(readOnly = true)
    public List<Payment> getAllPayments() {
        return paymentRepository.findAllByOrderByPaymentTimestampDesc();
    }
}
