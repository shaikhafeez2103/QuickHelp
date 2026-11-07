package com.quickhelp.repository;

import com.quickhelp.entity.Payment;
import com.quickhelp.entity.PaymentStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface PaymentRepository extends JpaRepository<Payment, Long> {
    Optional<Payment> findByBookingId(Long bookingId);
    Optional<Payment> findByTransactionReference(String transactionReference);
    List<Payment> findByStatusOrderByPaymentTimestampDesc(PaymentStatus status);
    List<Payment> findAllByOrderByPaymentTimestampDesc();
}
