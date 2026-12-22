package com.akshara.notifications;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import org.junit.jupiter.api.Test;

/**
 * Keeps docs/whatsapp/meta-templates.md (the list submitted to Meta for approval) in step with the message templates.
 * When a template changes, this test writes the new list to target/meta-templates.md: copy it over the doc and submit
 * the changed templates to Meta again.
 */
class MetaTemplatesTest {

    private static final Path DOC = Path.of("..", "docs", "whatsapp", "meta-templates.md");

    @Test
    void theListSubmittedToMetaMatchesTheTemplates() throws IOException {
        String expected = render();
        Files.writeString(Path.of("target", "meta-templates.md"), expected, StandardCharsets.UTF_8);
        assertThat(Files.exists(DOC)).as("docs/whatsapp/meta-templates.md exists").isTrue();
        assertThat(Files.readString(DOC, StandardCharsets.UTF_8).replace("\r\n", "\n"))
                .as("docs/whatsapp/meta-templates.md is out of date: copy backend/target/meta-templates.md over it")
                .isEqualTo(expected);
    }

    @Test
    void namesAreWhatMetaAllows() {
        for (String key : MessageTemplates.all().keySet()) {
            assertThat(MetaTemplates.name(key)).matches("[a-z0-9_]{1,512}");
        }
        assertThat(MetaTemplates.name(MessageTemplates.ABSENCE_ALERT)).isEqualTo("attendance_absence");
    }

    @Test
    void valuesAreNeverEmptyAndDatesAreWrittenOut() {
        Map<String, String> values = MetaTemplates.parameters(MessageTemplates.ABSENCE_ALERT,
                Map.of("guardian", "A\nB", "student", "", "class", "5 A", "school", "S", "date", "2026-12-23"));
        assertThat(values).containsEntry("guardian", "A B").containsEntry("student", "-")
                .containsEntry("date", "23 Dec 2026");
    }

    static String render() {
        StringBuilder out = new StringBuilder();
        out.append("# WhatsApp message templates for Meta approval\n\n")
                .append("Generated from `MessageTemplates` by `MetaTemplatesTest`; do not edit by hand.\n\n")
                .append("Submit each one in WhatsApp Manager > Message templates > Create template:\n\n")
                .append("- Category: **Utility** (school updates a parent expects; not marketing).\n")
                .append("- Name: exactly as below. Language: **English** (code `en`).\n")
                .append("- Variable type: **Name** (named variables), then paste the body as written.\n")
                .append("- Give each variable the sample shown, so Meta can review the text.\n\n")
                .append("A message whose template Meta has not approved fails with \"Meta has not approved this ")
                .append("message template yet\" in the school's message log; nothing else is affected.\n");
        MessageTemplates.all().keySet().stream().sorted().forEach(key -> {
            String body = MetaTemplates.body(key);
            out.append("\n## ").append(MetaTemplates.name(key)).append("\n\n```\n").append(body).append("\n```\n");
            var names = MessageTemplates.placeholders(MessageTemplates.englishText(key));
            if (!names.isEmpty()) {
                out.append("\nSamples: ");
                out.append(String.join(", ", names.stream().map(n -> "`" + n + "` = " + sample(n)).toList()));
                out.append("\n");
            }
            if (body.trim().endsWith("}}") || body.trim().startsWith("{{")) {
                out.append("\nNote: Meta may refuse a body that starts or ends with a variable; add a word there ")
                        .append("in the template if it is rejected.\n");
            }
        });
        return out.toString();
    }

    private static String sample(String name) {
        return switch (name) {
            case "guardian", "parent", "name", "recipient" -> "Anitha Sharma";
            case "student", "child" -> "Arjun Sharma";
            case "class", "section" -> "Class 5 A";
            case "school" -> "Rapolus Demo School";
            case "date" -> "23 Dec 2026";
            case "time" -> "10:30 AM";
            case "amount", "due", "paid", "balance", "price" -> "Rs 4,500";
            default -> "sample " + name;
        };
    }
}
