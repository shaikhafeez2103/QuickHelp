package com.quickhelp.repository;

import com.quickhelp.entity.Booking;
import com.quickhelp.entity.BookingStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface BookingRepository extends JpaRepository<Booking, Long> {
    Optional<Booking> findByBookingCode(String bookingCode);
    List<Booking> findByCitizenIdOrderByCreatedAtDesc(Long citizenId);
    List<Booking> findByAssistantIdOrderByCreatedAtDesc(Long assistantId);
    List<Booking> findByStatusOrderByCreatedAtDesc(BookingStatus status);
    List<Booking> findAllByOrderByCreatedAtDesc();

    List<Booking> findByCitizenIdAndBookingDateAndStatusIn(
            Long citizenId, LocalDate bookingDate, Collection<BookingStatus> statuses);

    List<Booking> findByAssistantIdAndBookingDateAndStatusIn(
            Long assistantId, LocalDate bookingDate, Collection<BookingStatus> statuses);

    long countByStatus(BookingStatus status);
    long countByCitizenIdAndStatusIn(Long citizenId, Collection<BookingStatus> statuses);
    long countByAssistantIdAndStatus(Long assistantId, BookingStatus status);
}
