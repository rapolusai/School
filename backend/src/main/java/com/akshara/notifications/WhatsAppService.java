package com.akshara.notifications;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import org.springframework.context.ApplicationEventPublisher;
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
    /** Under this many messages left the school's admins are warned (once), and again at none left. */
    public static final int LOW_BALANCE = 50;

    /** 0 enough, 1 low, 2 none left. */
    static int level(int credits) {
        return credits <= 0 ? 2 : credits < LOW_BALANCE ? 1 : 0;
    }

    /** {@code sendingLive}: Rapolus WhatsApp really reaches phones (the Meta sender is on), not only recorded. */
    public record SettingsView(WhatsAppMode mode, int credits, int packMessages, long packPricePaise,
            long waitingInOutbox, PackView openPack, boolean sendingLive) {
    }

    /** A pack the school asked to buy and Rapolus has not yet confirmed. */
    public record PackView(UUID id, int messages, long pricePaise, Instant requestedAt, String requestedBy) {

        static PackView of(WhatsAppPackOrder o) {
            return new PackView(o.getId(), o.getMessages(), o.getPricePaise(), o.getRequestedAt(),
                    o.getRequestedByName());
        }
    }

    public record PaidForm(@jakarta.validation.constraints.NotBlank @jakarta.validation.constraints.Size(max = 100)
            String reference) {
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
    private final WhatsAppPackOrderRepository packs;
    private final ApplicationEventPublisher events;
    private final boolean sendingLive;

    WhatsAppService(WhatsAppSettingsRepository settings, MessageRepository messages, AuditService audit,
            WhatsAppPackOrderRepository packs, ApplicationEventPublisher events,
            @org.springframework.beans.factory.annotation.Value("${akshara.notifications.whatsapp.sender:simulated}")
            String sender) {
        this.sendingLive = "meta".equalsIgnoreCase(sender == null ? "" : sender.trim());
        this.settings = settings;
        this.messages = messages;
        this.audit = audit;
        this.packs = packs;
        this.events = events;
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
        boolean taken = settings.useCredit() > 0;
        warnIfLow();
        return taken;
    }

    /** Tells the school's admins (once per level) that the balance is low or gone. */
    private void warnIfLow() {
        Integer credits = settings.currentCredits();
        int level = level(credits == null ? 0 : credits);
        if (level > 0 && settings.raiseWarning(level) > 0) {
            events.publishEvent(new WhatsAppBalanceLow(TenantContext.require(), credits == null ? 0 : credits,
                    level == 2, PACK_MESSAGES, PACK_PRICE_PAISE));
        }
    }

    @Transactional(readOnly = true)
    public SettingsView view() {
        TenantContext.require();
        WhatsAppSettings s = settings.findFirstBy().orElse(null);
        return new SettingsView(s == null ? WhatsAppMode.RAPOLUS : s.getMode(),
                s == null ? WhatsAppSettings.FREE_MESSAGES : s.getCredits(), PACK_MESSAGES, PACK_PRICE_PAISE,
                messages.countOwnWhatsApp(OWN_REASON),
                packs.findFirstByStatus(WhatsAppPackOrder.REQUESTED).map(PackView::of).orElse(null), sendingLive);
    }

    /** The school asks to buy a pack; it shows to the Super Admin until paid or cancelled. One open at a time. */
    @Transactional
    public SettingsView requestPack(String byName) {
        TenantContext.require();
        if (packs.findFirstByStatus(WhatsAppPackOrder.REQUESTED).isPresent()) {
            throw ApiException.conflict("A pack is already requested. Rapolus adds it once the payment is received.",
                    "pack");
        }
        WhatsAppPackOrder order = packs.saveAndFlush(new WhatsAppPackOrder(PACK_MESSAGES, PACK_PRICE_PAISE, byName));
        audit.record("whatsapp.pack_requested", "whatsapp_pack_order", order.getId(),
                Map.of("messages", PACK_MESSAGES, "pricePaise", PACK_PRICE_PAISE));
        return view();
    }

    /** The school (or the Super Admin, {@code by}) withdraws an open request. */
    @Transactional
    public SettingsView cancelPack(UUID packId, AuditService.Actor by) {
        TenantContext.require();
        WhatsAppPackOrder order = openPack(packId);
        order.cancel(by.name());
        packs.saveAndFlush(order);
        audit.record(by, "whatsapp.pack_cancelled", "whatsapp_pack_order", order.getId(), Map.of());
        return view();
    }

    /** Rapolus received the payment: the pack's messages are added and the school's admins are told. */
    @Transactional
    public SettingsView packPaid(UUID packId, String reference, AuditService.Actor by) {
        UUID tenantId = TenantContext.require();
        WhatsAppPackOrder order = openPack(packId);
        order.paid(reference.trim(), by.name());
        packs.saveAndFlush(order);
        WhatsAppSettings s = settings.findFirstBy().orElseGet(WhatsAppSettings::fresh);
        s.addCredits(order.getMessages());
        settings.saveAndFlush(s);
        audit.record(by, "whatsapp.pack_paid", "whatsapp_pack_order", order.getId(),
                Map.of("messages", order.getMessages(), "reference", reference.trim(), "balance", s.getCredits()));
        events.publishEvent(new WhatsAppPackAdded(tenantId, order.getId(), order.getMessages(), reference.trim(),
                s.getCredits()));
        return view();
    }

    private WhatsAppPackOrder openPack(UUID packId) {
        return packs.findById(packId).filter(WhatsAppPackOrder::isOpen)
                .orElseThrow(() -> ApiException.notFound("Pack request"));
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
