package com.akshara.fees;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import jakarta.validation.Valid;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * The school's own payment details (UPI ID, bank account) and the parents' "I have paid" messages the accountant
 * confirms or turns down.
 */
@RestController
@RequestMapping("/api/fees")
public class DirectPaymentController {

    private final DirectPayments direct;

    public DirectPaymentController(DirectPayments direct) {
        this.direct = direct;
    }

    @GetMapping("/payment-settings")
    @PreAuthorize(FeeSetupController.READ)
    public DirectPayments.SettingsView settings() {
        return direct.settings();
    }

    @PutMapping("/payment-settings")
    @PreAuthorize(FeeSetupController.MANAGE)
    public DirectPayments.SettingsView save(@Valid @RequestBody DirectPayments.SettingsForm request) {
        return direct.saveSettings(request);
    }

    @GetMapping("/claims")
    @PreAuthorize(FeeSetupController.COLLECT)
    public List<DirectPayments.ClaimView> claims(@RequestParam(defaultValue = "true") boolean pending) {
        return direct.list(pending);
    }

    @GetMapping("/claims/count")
    @PreAuthorize(FeeSetupController.COLLECT)
    public Map<String, Long> pendingCount() {
        return Map.of("pending", direct.pendingCount());
    }

    @PostMapping("/claims/{id}/confirm")
    @PreAuthorize(FeeSetupController.COLLECT)
    public DirectPayments.ClaimView confirm(@PathVariable UUID id) {
        return direct.confirm(id, null);
    }

    @PostMapping("/claims/{id}/reject")
    @PreAuthorize(FeeSetupController.COLLECT)
    public DirectPayments.ClaimView reject(@PathVariable UUID id,
            @Valid @RequestBody DirectPayments.RejectForm request) {
        return direct.reject(id, request, null);
    }
}
