package com.akshara.onboarding;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class DemoInfoControllerTest {

    @Test
    void showsTheDemoSignInsOnlyWhileTheDemoIsOn() {
        DemoInfoController.DemoInfo on = new DemoInfoController(true, "Demo@12345").info();
        assertThat(on.enabled()).isTrue();
        assertThat(on.schoolCode()).isEqualTo("demo");
        assertThat(on.password()).isEqualTo("Demo@12345");
        assertThat(on.logins()).extracting(DemoInfoController.DemoLogin::email)
                .startsWith("admin@demo.rapolus.test", "principal@demo.rapolus.test", "teacher@demo.rapolus.test");

        DemoInfoController.DemoInfo off = new DemoInfoController(false, "Demo@12345").info();
        assertThat(off.enabled()).isFalse();
        assertThat(off.password()).isNull();
        assertThat(off.logins()).isEmpty();

        assertThat(new DemoInfoController(true, "short").info().enabled()).isFalse();
    }
}
