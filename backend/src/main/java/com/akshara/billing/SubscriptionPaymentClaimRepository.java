package com.akshara.billing;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

interface SubscriptionPaymentClaimRepository extends JpaRepository<SubscriptionPaymentClaim, UUID> {

    List<SubscriptionPaymentClaim> findTop50ByOrderByClaimedAtDesc();

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from SubscriptionPaymentClaim c where c.id = ?1")
    Optional<SubscriptionPaymentClaim> lock(UUID id);

    @Query("select count(c) > 0 from SubscriptionPaymentClaim c where c.mode = ?1 and upper(c.reference) = upper(?2) "
            + "and c.status <> com.akshara.billing.SubscriptionPaymentClaim.Status.REJECTED")
    boolean referenceTaken(PaymentMode mode, String reference);

    @Query("select count(c) > 0 from SubscriptionPaymentClaim c where c.invoiceId = ?1 "
            + "and c.status = com.akshara.billing.SubscriptionPaymentClaim.Status.PENDING")
    boolean openFor(UUID invoiceId);
}
