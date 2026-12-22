package com.akshara.notifications;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/**
 * Click-to-chat links (https://wa.me/&lt;number&gt;?text=…) that open WhatsApp on the user's own phone or computer with
 * the recipient and the text filled in. Indian numbers without a country code get 91.
 */
final class WaLink {

    private WaLink() {
    }

    /** The number in the international form wa.me expects: digits only, with the country code. */
    static String number(String phone) {
        String digits = phone == null ? "" : phone.replaceAll("[^0-9]", "");
        if (digits.startsWith("00")) {
            digits = digits.substring(2);
        }
        if (digits.length() == 11 && digits.startsWith("0")) {
            digits = digits.substring(1);
        }
        if (digits.length() == 10) {
            return "91" + digits;
        }
        return digits;
    }

    static String link(String phone, String text) {
        String encoded = URLEncoder.encode(text == null ? "" : text, StandardCharsets.UTF_8).replace("+", "%20");
        return "https://wa.me/" + number(phone) + "?text=" + encoded;
    }
}
