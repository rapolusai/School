package com.akshara.notifications;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

interface WhatsAppSettingsRepository extends JpaRepository<WhatsAppSettings, UUID> {

    /** The school's settings; row-level security leaves at most one row. */
    Optional<WhatsAppSettings> findFirstBy();

    /** Takes one message off the school's balance; 0 when there is none left. */
    @Modifying
    @Query(value = "update notifications.whatsapp_settings set credits = credits - 1, updated_at = now() "
            + "where credits > 0", nativeQuery = true)
    int useCredit();
}
