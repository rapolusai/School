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

/**
 * The Super Admin sees every school's WhatsApp balance, adds Rapolus WhatsApp messages, and confirms (or cancels) the
 * packs schools asked to buy.
 */
@RestController
@RequestMapping("/api/platform")
@PreAuthorize("hasAuthority('platform.admin')")
public class PlatformWhatsAppController {

    private final WhatsAppService whatsApp;
    private final WhatsAppOverview overview;
    private final TenantDirectory tenants;

    public PlatformWhatsAppController(WhatsAppService whatsApp, WhatsAppOverview overview, TenantDirectory tenants) {
        this.whatsApp = whatsApp;
        this.overview = overview;
        this.tenants = tenants;
    }

    @GetMapping("/whatsapp")
    public List<WhatsAppOverview.Row> all() {
        return overview.rows();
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
        return TenantContext.runAs(id, () -> whatsApp.addCredits(request.messages(), actor()));
    }

    @PostMapping("/schools/{id}/whatsapp/packs/{packId}/paid")
    public WhatsAppService.SettingsView packPaid(@PathVariable UUID id, @PathVariable UUID packId,
            @Valid @RequestBody WhatsAppService.PaidForm request) {
        school(id);
        return TenantContext.runAs(id, () -> whatsApp.packPaid(packId, request.reference(), actor()));
    }

    @PostMapping("/schools/{id}/whatsapp/packs/{packId}/cancel")
    public WhatsAppService.SettingsView cancelPack(@PathVariable UUID id, @PathVariable UUID packId) {
        school(id);
        return TenantContext.runAs(id, () -> whatsApp.cancelPack(packId, actor()));
    }

    private static Actor actor() {
        return new Actor(CurrentUser.requireId(), CurrentUser.name().orElse("Super Admin"));
    }

    private void school(UUID id) {
        tenants.findById(id).orElseThrow(() -> ApiException.notFound("School"));
    }
}
