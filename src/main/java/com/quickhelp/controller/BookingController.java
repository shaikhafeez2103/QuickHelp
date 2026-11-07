package com.quickhelp.controller;

import com.quickhelp.dto.BookingActionRequest;
import com.quickhelp.dto.BookingDto;
import com.quickhelp.dto.CreateBookingRequest;
import com.quickhelp.security.CustomUserDetails;
import com.quickhelp.service.BookingService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/bookings")
public class BookingController {

    private final BookingService bookingService;

    public BookingController(BookingService bookingService) {
        this.bookingService = bookingService;
    }

    @PostMapping
    public ResponseEntity<BookingDto> createBooking(
            @AuthenticationPrincipal CustomUserDetails currentUser,
            @Valid @RequestBody CreateBookingRequest req) {
        BookingDto created = bookingService.createBooking(currentUser.getId(), req);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @GetMapping("/citizen")
    public ResponseEntity<List<BookingDto>> getCitizenBookings(
            @AuthenticationPrincipal CustomUserDetails currentUser) {
        return ResponseEntity.ok(bookingService.getCitizenBookings(currentUser.getId()));
    }

    @GetMapping("/assistant")
    public ResponseEntity<List<BookingDto>> getAssistantBookings(
            @AuthenticationPrincipal CustomUserDetails currentUser) {
        return ResponseEntity.ok(bookingService.getAssistantBookings(currentUser.getId()));
    }

    @GetMapping("/{id}")
    public ResponseEntity<BookingDto> getBookingDetails(
            @PathVariable Long id,
            @AuthenticationPrincipal CustomUserDetails currentUser) {
        return ResponseEntity.ok(bookingService.getBookingDetails(id, currentUser.getId()));
    }

    @PutMapping("/{id}/accept")
    public ResponseEntity<BookingDto> acceptBooking(
            @PathVariable Long id,
            @AuthenticationPrincipal CustomUserDetails currentUser) {
        return ResponseEntity.ok(bookingService.acceptBooking(id, currentUser.getId()));
    }

    @PutMapping("/{id}/reject")
    public ResponseEntity<BookingDto> rejectBooking(
            @PathVariable Long id,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            @RequestBody(required = false) BookingActionRequest req) {
        return ResponseEntity.ok(bookingService.rejectBooking(id, currentUser.getId(), req));
    }

    @PutMapping("/{id}/start")
    public ResponseEntity<BookingDto> startService(
            @PathVariable Long id,
            @AuthenticationPrincipal CustomUserDetails currentUser) {
        return ResponseEntity.ok(bookingService.startService(id, currentUser.getId()));
    }

    @PutMapping("/{id}/complete")
    public ResponseEntity<BookingDto> completeService(
            @PathVariable Long id,
            @AuthenticationPrincipal CustomUserDetails currentUser) {
        return ResponseEntity.ok(bookingService.completeService(id, currentUser.getId()));
    }

    @PutMapping("/{id}/cancel")
    public ResponseEntity<BookingDto> cancelBooking(
            @PathVariable Long id,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            @RequestBody(required = false) BookingActionRequest req) {
        return ResponseEntity.ok(bookingService.cancelBooking(id, currentUser.getId(), req));
    }
}
