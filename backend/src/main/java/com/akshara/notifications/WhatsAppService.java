package com.akshara.notifications;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.akshara.audit.AuditService;
import com.akshara.shared.ApiException;
import com.akshara.shared.TenantContext;

/**
 * The school's WhatsApp choice. OFF: nothing goes on WhatsApp. OWN: messages wait in the WhatsApp outbox and staff send
 * each from the school's own WhatsApp with one tap (free). RAPOLUS: sent from Rapolus's WhatsApp Business number, one
 * message off the school's balance each (packs bought from Rapolus; every school starts with
 * {@value WhatsAppSettings#FREE_MESSAGES} free).
 */
@Service
public class WhatsAppService {

    /** Why a WhatsApp message was not sent with WhatsApp off. */
    static final String OFF_REASON = "WhatsApp is off for this school";
    /** Marks a message waiting in the school's own-WhatsApp outbox. */
    static final String OWN_REASON = "To send from the school's own WhatsApp";
    /** Why a message was not sent with no Rapolus WhatsApp messages left. */
    static final String NO_CREDITS_REASON = "No Rapolus WhatsApp messages left: buy a pack";
    /** What a message sent from the school's own WhatsApp records as its provider reference. */
    static final String OWN_REF = "own-whatsapp";

    /** The pack the school buys from Rapolus (placeholder price until Rapolus confirms it). */
    public static final int PACK_MESSAGES = 1000;
    public static final long PACK_PRICE_PAISE = 499_00;

    /** Below this many messages left, the school's admins see a warning to buy a pack. */
    public static final int LOW_BALANCE = 50;

    public record SettingsView(WhatsAppMode mode, int credits, int packMessages, long packPricePaise,
            long waitingInOutbox, int lowBalance, Instant packRequestedAt) {
    }

    public record ModeForm(@NotNull WhatsAppMode mode) {
    }

    public record CreditsForm(@NotNull @Min(1) @Max(1_000_000) Integer messages) {
    }

    /** One message waiting to be sent from the school's own WhatsApp: the number and text to open it with. */
    public record OutboxItem(UUID id, Instant createdAt, String recipientName, String phone, String text,
            String about) {
    }

    private final WhatsAppSettingsRepository settings;
    private final MessageRepository messages;
    private final AuditService audit;

    WhatsAppService(WhatsAppSettingsRepository settings, MessageRepository messages, AuditService audit) {
        this.settings = settings;
        this.messages = messages;
        this.audit = audit;
    }

    /** The school's mode (RAPOLUS when it never chose). Runs in the caller's transaction. */
    WhatsAppMode mode() {
        return settings.findFirstBy().map(WhatsAppSettings::getMode).orElse(WhatsAppMode.RAPOLUS);
    }

    /** Takes one Rapolus WhatsApp message off the school's balance; false when there is none left. */
    boolean takeCredit() {
        if (settings.findFirstBy().isEmpty()) {
            settings.saveAndFlush(WhatsAppSettings.fresh());
        }
        return settings.useCredit() > 0;
    }

    /** A school's WhatsApp choice and balance as the Super Admin's schools list shows it. */
    public record Balance(UUID tenantId, WhatsAppMode mode, int credits, Instant packRequestedAt) {
    }

    /** The choice and balance of each of these schools; a school that never changed anything has the defaults. */
    @Transactional(readOnly = true)
    public List<Balance> balances(List<UUID> tenantIds) {
        Map<UUID, Balance> saved = new HashMap<>();
        for (Object[] row : settings.allBalances()) {
            UUID tenantId = (UUID) row[0];
            saved.put(tenantId, new Balance(tenantId, WhatsAppMode.valueOf((String) row[1]),
                    ((Number) row[2]).intValue(), toInstant(row[3])));
        }
        return tenantIds.stream()
                .map(id -> saved.getOrDefault(id, new Balance(id, WhatsAppMode.RAPOLUS, WhatsAppSettings.FREE_MESSAGES, null)))
                .toList();
    }

    @Transactional(readOnly = true)
    public SettingsView view() {
        TenantContext.require();
        WhatsAppSettings s = settings.findFirstBy().orElse(null);
        return new SettingsView(s == null ? WhatsAppMode.RAPOLUS : s.getMode(),
                s == null ? WhatsAppSettings.FREE_MESSAGES : s.getCredits(), PACK_MESSAGES, PACK_PRICE_PAISE,
                messages.countOwnWhatsApp(OWN_REASON), LOW_BALANCE, s == null ? null : s.getPackRequestedAt());
    }

    @Transactional
    public SettingsView changeMode(WhatsAppMode mode) {
        TenantContext.require();
        WhatsAppSettings s = settings.findFirstBy().orElseGet(WhatsAppSettings::fresh);
        WhatsAppMode before = s.getMode();
        s.changeMode(mode);
        settings.saveAndFlush(s);
        if (before != mode) {
            audit.record("whatsapp.mode_changed", "whatsapp_settings", s.getId(),
                    Map.of("from", before.name(), "to", mode.name()));
        }
        return view();
    }

    /** Rapolus adds a paid pack (or a goodwill top-up) to the school's balance. */
    @Transactional
    public SettingsView addCredits(int messagesToAdd, AuditService.Actor by) {
        TenantContext.require();
        WhatsAppSettings s = settings.findFirstBy().orElseGet(WhatsAppSettings::fresh);
        s.addCredits(messagesToAdd);
        settings.saveAndFlush(s);
        audit.record(by, "whatsapp.credits_added", "whatsapp_settings", s.getId(),
                Map.of("messages", messagesToAdd, "balance", s.getCredits()));
        return view();
    }

    /** A school admin asks Rapolus for a message pack; Rapolus collects the payment and adds it. */
    @Transactional
    public SettingsView requestPack() {
        TenantContext.require();
        WhatsAppSettings s = settings.findFirstBy().orElseGet(WhatsAppSettings::fresh);
        s.requestPack();
        settings.saveAndFlush(s);
        audit.record("whatsapp.pack_requested", "whatsapp_settings", s.getId(),
                Map.of("messages", PACK_MESSAGES, "pricePaise", PACK_PRICE_PAISE, "balance", s.getCredits()));
        return view();
    }

    private static Instant toInstant(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Instant i) {
            return i;
        }
        if (value instanceof java.time.OffsetDateTime o) {
            return o.toInstant();
        }
        if (value instanceof java.sql.Timestamp t) {
            return t.toInstant();
        }
        throw new IllegalStateException("Unexpected timestamp type " + value.getClass());
    }

    @Transactional(readOnly = true)
    public List<OutboxItem> outbox() {
        TenantContext.require();
        return messages.ownWhatsApp(OWN_REASON, Limit.of(200)).stream()
                .map(m -> new OutboxItem(m.getId(), m.getCreatedAt(), m.getRecipientName(), m.getRecipient(),
                        m.getBody(), m.getRelatedLabel()))
                .toList();
    }

    /** Staff sent it from the school's WhatsApp: it leaves the outbox and the log shows it sent. */
    @Transactional
    public void markSent(UUID id) {
        TenantContext.require();
        Message message = messages.findById(id).filter(m -> m.getChannel() == Channel.WHATSAPP
                && m.getStatus() == MessageStatus.SKIPPED && OWN_REASON.equals(m.getLastError()))
                .orElseThrow(() -> ApiException.notFound("Message"));
        message.delivered(MessageStatus.SENT, OWN_REF, Instant.now());
        messages.saveAndFlush(message);
        audit.record("whatsapp.sent_from_own", "message", id, Map.of("to", message.getRecipientName() == null ? ""
                : message.getRecipientName()));
    }
}
