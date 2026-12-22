package com.akshara.fees;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

interface PaymentSettingsRepository extends JpaRepository<PaymentSettings, UUID> {

    /** The school's settings; row-level security leaves at most one row. */
    Optional<PaymentSettings> findFirstBy();
}
