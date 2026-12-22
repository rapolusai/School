package com.akshara.notifications;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * How each message template is named and filled in on Meta's side. Every template is submitted once to Meta, in
 * English, under {@link #name}, with its {placeholders} written as named variables ({@code {{student}}}); see
 * docs/whatsapp/meta-templates.md, which {@code MetaTemplatesTest} keeps in step with {@link MessageTemplates}.
 */
public final class MetaTemplates {

    /** The one language the templates are approved in (the owner chose English only, 2026-12-22). */
    public static final String LANGUAGE = "en";

    private static final Pattern PLACEHOLDER = Pattern.compile("\\{(\\w+)}");

    private MetaTemplates() {
    }

    /** "attendance.absence" becomes "attendance_absence": Meta allows lower-case letters, digits and "_". */
    public static String name(String templateKey) {
        return templateKey.toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9_]", "_");
    }

    /** The template's English text with Meta's {{name}} variables in place of {name}. */
    public static String body(String templateKey) {
        return PLACEHOLDER.matcher(MessageTemplates.englishText(templateKey)).replaceAll("{{$1}}");
    }

    /**
     * The values for the template's variables, in the order they appear, as Meta wants them: dates written out
     * ("23 Dec 2026"), no line breaks or tabs, never empty (Meta refuses an empty variable).
     */
    public static Map<String, String> parameters(String templateKey, Map<String, String> params) {
        Map<String, String> values = new LinkedHashMap<>();
        Matcher m = PLACEHOLDER.matcher(MessageTemplates.englishText(templateKey));
        while (m.find()) {
            String name = m.group(1);
            String raw = params.getOrDefault(name, "");
            String value = "date".equals(name) ? MessageTemplates.formatDate(raw, MessageTemplates.ENGLISH) : raw;
            value = value.replaceAll("[\\p{Cntrl}]+", " ").replaceAll(" {4,}", "   ").trim();
            values.putIfAbsent(name, value.isEmpty() ? "-" : value);
        }
        return values;
    }
}
