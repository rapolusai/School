package com.akshara.notifications;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface TemplateOverrideRepository extends JpaRepository<TemplateOverride, UUID> {

    Optional<TemplateOverride> findByTemplateKey(String templateKey);
}
