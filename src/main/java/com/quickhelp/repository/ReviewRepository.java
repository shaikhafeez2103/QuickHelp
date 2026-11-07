package com.quickhelp.repository;

import com.quickhelp.entity.Review;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ReviewRepository extends JpaRepository<Review, Long> {
    Optional<Review> findByBookingId(Long bookingId);
    boolean existsByBookingId(Long bookingId);
    List<Review> findByCitizenIdOrderByCreatedAtDesc(Long citizenId);
    List<Review> findByAssistantIdOrderByCreatedAtDesc(Long assistantId);
    List<Review> findByComplaintTrueOrderByCreatedAtDesc();
    List<Review> findAllByOrderByCreatedAtDesc();
}
