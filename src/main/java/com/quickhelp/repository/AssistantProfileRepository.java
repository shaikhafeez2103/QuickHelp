package com.quickhelp.repository;

import com.quickhelp.entity.ApplicationStatus;
import com.quickhelp.entity.AssistantProfile;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface AssistantProfileRepository extends JpaRepository<AssistantProfile, Long> {
    Optional<AssistantProfile> findByUserId(Long userId);
    List<AssistantProfile> findByVerificationStatusOrderByAppliedAtDesc(ApplicationStatus status);
    List<AssistantProfile> findByVerificationStatusAndAvailableTrueOrderByAverageRatingDesc(ApplicationStatus status);
    List<AssistantProfile> findAllByOrderByAppliedAtDesc();
    long countByVerificationStatus(ApplicationStatus status);
}
