package com.akshara.notifications;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface WhatsAppPackOrderRepository extends JpaRepository<WhatsAppPackOrder, UUID> {

    /** The school's open request, if any (row-level security leaves the current school's rows). */
    Optional<WhatsAppPackOrder> findFirstByStatus(String status);
}
