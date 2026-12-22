package com.akshara.notifications;

import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** The school's WhatsApp choice (settings.manage) and its own-WhatsApp outbox (messages.read). */
@RestController
@RequestMapping("/api/whatsapp")
public class WhatsAppController {

    private final WhatsAppService whatsApp;

    public WhatsAppController(WhatsAppService whatsApp) {
        this.whatsApp = whatsApp;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('settings.manage') or hasAuthority('messages.read')")
    public WhatsAppService.SettingsView settings() {
        return whatsApp.view();
    }

    @PutMapping
    @PreAuthorize("hasAuthority('settings.manage')")
    public WhatsAppService.SettingsView change(@Valid @RequestBody WhatsAppService.ModeForm request) {
        return whatsApp.changeMode(request.mode());
    }

    /** Asks Rapolus for a pack of messages; Rapolus adds them once the school has paid. */
    @PostMapping("/packs")
    @PreAuthorize("hasAuthority('settings.manage')")
    public WhatsAppService.SettingsView requestPack() {
        return whatsApp.requestPack(com.akshara.shared.CurrentUser.name().orElse("School admin"));
    }

    @PostMapping("/packs/{packId}/cancel")
    @PreAuthorize("hasAuthority('settings.manage')")
    public WhatsAppService.SettingsView cancelPack(@PathVariable UUID packId) {
        return whatsApp.cancelPack(packId, new com.akshara.audit.AuditService.Actor(
                com.akshara.shared.CurrentUser.requireId(),
                com.akshara.shared.CurrentUser.name().orElse("School admin")));
    }

    @GetMapping("/outbox")
    @PreAuthorize(MessageController.READ)
    public List<WhatsAppService.OutboxItem> outbox() {
        return whatsApp.outbox();
    }

    @PostMapping("/outbox/{id}/sent")
    @PreAuthorize(MessageController.READ)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void sent(@PathVariable UUID id) {
        whatsApp.markSent(id);
    }
}
