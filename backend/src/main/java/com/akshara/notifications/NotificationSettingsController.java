package com.akshara.notifications;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Absence alert and quiet-hour settings of the school (settings.manage). */
@RestController
@RequestMapping("/api/notifications/settings")
public class NotificationSettingsController {

    static final String MANAGE = "hasAuthority('settings.manage')";
    static final String TIME = "^([01][0-9]|2[0-3]):[0-5][0-9]$";
    static final String TIME_MESSAGE = "Use a 24-hour time such as 21:00.";
    private static final DateTimeFormatter HH_MM = DateTimeFormatter.ofPattern("HH:mm");

    private final NotificationSettingsService settings;
    private final WhatsAppSending sending;

    public NotificationSettingsController(NotificationSettingsService settings, WhatsAppSending sending) {
        this.settings = settings;
        this.sending = sending;
    }

    /** {@code whatsAppMode} is the mode in force; {@code whatsAppModeChosen} is false while the default applies. */
    public record SettingsView(boolean absenceAlertsEnabled, AlertChannel absenceAlertChannel, String alertLanguage,
            boolean quietHoursEnabled, String quietHoursStart, String quietHoursEnd, WhatsAppMode whatsAppMode,
            boolean whatsAppModeChosen) {
    }

    private SettingsView view(MessageSettings s) {
        return new SettingsView(s.absenceAlertsEnabled(), s.absenceAlertChannel(), s.alertLanguage(),
                s.quietHoursEnabled(), HH_MM.format(s.quietHoursStart()), HH_MM.format(s.quietHoursEnd()),
                sending.modeOf(s), s.whatsAppMode() != null);
    }

    public record SettingsRequest(
            @NotNull Boolean absenceAlertsEnabled,
            @NotNull AlertChannel absenceAlertChannel,
            @NotNull @Pattern(regexp = "^(en|hi|te)$", message = "Choose English, Hindi or Telugu.") String alertLanguage,
            @NotNull Boolean quietHoursEnabled,
            @NotNull @Pattern(regexp = TIME, message = TIME_MESSAGE) String quietHoursStart,
            @NotNull @Pattern(regexp = TIME, message = TIME_MESSAGE) String quietHoursEnd,
            /* Optional: left out, the mode stays as it is. */
            WhatsAppMode whatsAppMode) {
    }

    @GetMapping
    @PreAuthorize(MANAGE)
    public SettingsView get() {
        return view(settings.current());
    }

    @PutMapping
    @PreAuthorize(MANAGE)
    public SettingsView update(@Valid @RequestBody SettingsRequest request) {
        MessageSettings values = new MessageSettings(request.absenceAlertsEnabled(), request.absenceAlertChannel(),
                request.alertLanguage(), request.quietHoursEnabled(), LocalTime.parse(request.quietHoursStart()),
                LocalTime.parse(request.quietHoursEnd()), request.whatsAppMode());
        return view(settings.update(values, null));
    }
}
