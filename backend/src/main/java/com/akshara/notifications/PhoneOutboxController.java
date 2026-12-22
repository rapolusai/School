package com.akshara.notifications;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.akshara.audit.AuditService.Actor;
import com.akshara.notifications.PhoneOutboxService.OutboxPage;
import com.akshara.notifications.PhoneOutboxService.OutboxResult;
import com.akshara.notifications.PhoneOutboxService.OutboxSummary;
import com.akshara.shared.CurrentUser;

/** The "Send from your phone" page (messages.send): WhatsApp messages waiting for a member of staff to send. */
@RestController
@RequestMapping("/api/messages/phone-outbox")
public class PhoneOutboxController {

    static final String SEND = "hasAuthority('messages.send')";

    private final PhoneOutboxService outbox;

    public PhoneOutboxController(PhoneOutboxService outbox) {
        this.outbox = outbox;
    }

    public record SkipAllRequest(@Size(max = 100) String templateKey, Instant before) {
    }

    @GetMapping
    @PreAuthorize(SEND)
    public OutboxPage list(@RequestParam(required = false) @Size(max = 100) String templateKey,
            @RequestParam(defaultValue = "0") @Min(0) @Max(100_000) int page,
            @RequestParam(defaultValue = "25") @Min(1) @Max(PhoneOutboxService.MAX_PAGE_SIZE) int size) {
        return outbox.list(templateKey, page, size);
    }

    @GetMapping("/summary")
    @PreAuthorize(SEND)
    public OutboxSummary summary() {
        return outbox.summary();
    }

    @PostMapping("/{id}/sent")
    @PreAuthorize(SEND)
    public OutboxResult sent(@PathVariable UUID id) {
        return outbox.markSent(id, actor());
    }

    @PostMapping("/{id}/skip")
    @PreAuthorize(SEND)
    public OutboxResult skip(@PathVariable UUID id) {
        return outbox.skip(id, actor());
    }

    @PostMapping("/skip-all")
    @PreAuthorize(SEND)
    public Map<String, Integer> skipAll(@Valid @RequestBody(required = false) SkipAllRequest request) {
        String key = request == null || request.templateKey() == null || request.templateKey().isBlank() ? null
                : request.templateKey();
        return Map.of("skipped", outbox.skipAll(key, request == null ? null : request.before(), actor()));
    }

    private static Actor actor() {
        return new Actor(CurrentUser.requireId(), CurrentUser.name().orElse(null));
    }
}
