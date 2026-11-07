package com.quickhelp.controller;

import com.quickhelp.dto.ReviewDto;
import com.quickhelp.dto.ReviewRequest;
import com.quickhelp.security.CustomUserDetails;
import com.quickhelp.service.ReviewService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/reviews")
public class ReviewController {

    private final ReviewService reviewService;

    public ReviewController(ReviewService reviewService) {
        this.reviewService = reviewService;
    }

    @PostMapping
    public ResponseEntity<ReviewDto> submitReview(
            @AuthenticationPrincipal CustomUserDetails currentUser,
            @Valid @RequestBody ReviewRequest req) {
        ReviewDto created = reviewService.submitReview(currentUser.getId(), req);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @GetMapping("/my")
    public ResponseEntity<List<ReviewDto>> getMyReviews(
            @AuthenticationPrincipal CustomUserDetails currentUser) {
        return ResponseEntity.ok(reviewService.getMyReviews(currentUser.getId(), currentUser.getRole()));
    }

    @GetMapping("/public")
    public ResponseEntity<List<ReviewDto>> getPublicReviews() {
        return ResponseEntity.ok(reviewService.getPublicReviews());
    }
}
