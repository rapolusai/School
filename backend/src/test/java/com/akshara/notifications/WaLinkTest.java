package com.akshara.notifications;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class WaLinkTest {

    @Test
    void indianNumbersGetTheCountryCode() {
        assertThat(WaLink.number("9876500001")).isEqualTo("919876500001");
        assertThat(WaLink.number("+91 98765 00002")).isEqualTo("919876500002");
        assertThat(WaLink.number("09876500003")).isEqualTo("919876500003");
        assertThat(WaLink.number("0091-98765-00004")).isEqualTo("919876500004");
        assertThat(WaLink.number("+971 50 123 4567")).isEqualTo("971501234567");
    }

    @Test
    void theTextIsEncodedWithSpacesAsPercent20() {
        assertThat(WaLink.link("9876500001", "Dear Lata, Asha & Bala: 100% present?"))
                .isEqualTo("https://wa.me/919876500001?text=Dear%20Lata%2C%20Asha%20%26%20Bala%3A%20100%25%20present%3F");
        assertThat(WaLink.link("9876500001", "ప్రియమైన")).startsWith("https://wa.me/919876500001?text=%E0%B0");
    }
}
