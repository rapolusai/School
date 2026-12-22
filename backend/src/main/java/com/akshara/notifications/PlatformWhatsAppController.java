package com.akshara.notifications;

import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.akshara.audit.AuditService.Actor;
import com.akshara.platform.TenantDirectory;
import com.akshara.shared.ApiException;
import com.akshara.shared.CurrentUser;
import com.akshara.shared.TenantContext;

/** The Super Admin sees a school's WhatsApp choice and adds Rapolus WhatsApp messages it bought. */
@RestController
@RequestMapping("/api/platform")
@PreAuthorize("hasAuthority('platform.admin')")
public class PlatformWhatsAppController {

    private final WhatsAppService whatsApp;
    private final TenantDirectory tenants;

    public PlatformWhatsAppController(WhatsAppService whatsApp, TenantDirectory tenants) {
        this.whatsApp = whatsApp;
        this.tenants = tenants;
    }

    /** Every school's WhatsApp choice and Rapolus message balance, for the schools list. */
    @GetMapping("/whatsapp/balances")
    public List<WhatsAppService.Balance> balances() {
        return whatsApp.balances(tenants.summaries().stream().map(t -> t.id()).toList());
    }

    @GetMapping("/schools/{id}/whatsapp")
    public WhatsAppService.SettingsView settings(@PathVariable UUID id) {
        school(id);
        return TenantContext.runAs(id, whatsApp::view);
    }

    @PostMapping("/schools/{id}/whatsapp/credits")
    public WhatsAppService.SettingsView addCredits(@PathVariable UUID id,
            @Valid @RequestBody WhatsAppService.CreditsForm request) {
        school(id);
        Actor by = new Actor(CurrentUser.requireId(), CurrentUser.name().orElse("Super Admin"));
        return TenantContext.runAs(id, () -> whatsApp.addCredits(request.messages(), by));
    }

    private void school(UUID id) {
        tenants.findById(id).orElseThrow(() -> ApiException.notFound("School"));
    }
}
