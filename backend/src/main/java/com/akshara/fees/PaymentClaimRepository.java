package com.akshara.fees;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

interface PaymentClaimRepository extends JpaRepository<PaymentClaim, UUID> {

    List<PaymentClaim> findTop200ByStatusOrderByClaimedAtAsc(PaymentClaim.Status status);

    List<PaymentClaim> findTop200ByOrderByClaimedAtDesc();

    List<PaymentClaim> findTop50ByStudentIdOrderByClaimedAtDesc(UUID studentId);

    @Query("select count(c) from PaymentClaim c where c.status = com.akshara.fees.PaymentClaim.Status.PENDING")
    long countPending();

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from PaymentClaim c where c.id = ?1")
    Optional<PaymentClaim> lock(UUID id);

    @Query("select count(c) > 0 from PaymentClaim c where c.mode = ?1 and upper(c.reference) = upper(?2) "
            + "and c.status <> com.akshara.fees.PaymentClaim.Status.REJECTED")
    boolean referenceTaken(PaymentMode mode, String reference);
}
