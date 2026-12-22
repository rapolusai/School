package com.akshara.notifications;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.akshara.audit.AuditService;
import com.akshara.shared.ApiException;
import com.akshara.shared.CurrentUser;
import com.akshara.shared.TenantContext;

/**
 * A school's own English wording for its messages. It is used for email and for the school's own WhatsApp; Rapolus
 * WhatsApp always sends the wording Meta approved. The new wording must keep every {placeholder} of the original and
 * add none, so the message still carries the student, the date, the amount and the rest.
 */
@Service
public class TemplateWordingService {

    public record TemplateView(String key, String defaultText, String text, List<String> placeholders,
            String updatedBy, Instant updatedAt) {
    }

    public record WordingForm(@NotBlank @Size(min = 10, max = 1000) String text) {
    }

    private final TemplateOverrideRepository overrides;
    private final AuditService audit;

    TemplateWordingService(TemplateOverrideRepository overrides, AuditService audit) {
        this.overrides = overrides;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public List<TemplateView> list() {
        TenantContext.require();
        Map<String, TemplateOverride> mine = new java.util.HashMap<>();
        overrides.findAll().forEach(o -> mine.put(o.getTemplateKey(), o));
        return MessageTemplates.editable().stream().map(key -> view(key, mine.get(key))).toList();
    }

    @Transactional
    public TemplateView save(String key, String text) {
        TenantContext.require();
        requireEditable(key);
        String body = text.strip();
        Set<String> wanted = MessageTemplates.placeholders(MessageTemplates.englishText(key));
        Set<String> used = MessageTemplates.placeholders(body);
        if (!used.equals(wanted)) {
            Set<String> missing = new java.util.TreeSet<>(wanted);
            missing.removeAll(used);
            Set<String> unknown = new java.util.TreeSet<>(used);
            unknown.removeAll(wanted);
            throw ApiException.badRequest((missing.isEmpty() ? "" : "Keep " + braces(missing) + ". ")
                    + (unknown.isEmpty() ? "" : "Remove " + braces(unknown) + ": the app cannot fill it in."), "text");
        }
        String by = CurrentUser.name().orElse("School admin");
        TemplateOverride o = overrides.findByTemplateKey(key).orElse(null);
        if (o == null) {
            o = new TemplateOverride(key, body, by);
        } else {
            o.change(body, by);
        }
        o = overrides.saveAndFlush(o);
        audit.record("message_template.changed", "message_template", key, Map.of("template", key));
        return view(key, o);
    }

    @Transactional
    public TemplateView reset(String key) {
        TenantContext.require();
        requireEditable(key);
        overrides.findByTemplateKey(key).ifPresent(o -> {
            overrides.delete(o);
            overrides.flush();
            audit.record("message_template.reset", "message_template", key, Map.of("template", key));
        });
        return view(key, null);
    }

    /** The school's wording for {@code key}, if it set one. Runs in the caller's transaction. */
    java.util.Optional<String> wording(String key) {
        return MessageTemplates.isEditable(key) ? overrides.findByTemplateKey(key).map(TemplateOverride::getBody)
                : java.util.Optional.empty();
    }

    private static void requireEditable(String key) {
        if (!MessageTemplates.isEditable(key)) {
            throw ApiException.notFound("Message template");
        }
    }

    private static String braces(Set<String> names) {
        return String.join(", ", names.stream().map(n -> "{" + n + "}").toList());
    }

    private static TemplateView view(String key, TemplateOverride o) {
        String original = MessageTemplates.englishText(key);
        return new TemplateView(key, original, o == null ? null : o.getBody(),
                List.copyOf(MessageTemplates.placeholders(original)), o == null ? null : o.getUpdatedByName(),
                o == null ? null : o.getUpdatedAt());
    }
}
