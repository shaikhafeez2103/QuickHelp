package com.quickhelp.controller;

import com.quickhelp.entity.Payment;
import com.quickhelp.security.CustomUserDetails;
import com.quickhelp.service.PaymentService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/payments")
public class PaymentController {

    private final PaymentService paymentService;

    public PaymentController(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    @GetMapping("/booking/{bookingId}")
    public ResponseEntity<Payment> getBookingPaymentDetails(
            @PathVariable Long bookingId,
            @AuthenticationPrincipal CustomUserDetails currentUser) {
        return ResponseEntity.ok(paymentService.getPaymentByBookingId(bookingId, currentUser.getId()));
    }

    @PostMapping("/booking/{bookingId}")
    public ResponseEntity<Payment> recordOrUpdatePayment(
            @PathVariable Long bookingId,
            @RequestBody(required = false) Map<String, String> payload,
            @AuthenticationPrincipal CustomUserDetails currentUser) {
        String method = payload != null ? payload.get("paymentMethod") : "CASH_AFTER_SERVICE";
        String status = payload != null ? payload.get("status") : "PAID";
        return ResponseEntity.ok(paymentService.recordOrUpdatePayment(bookingId, method, status, currentUser.getId()));
    }
}
