package com.akshara.onboarding;

import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * The shared demo school's sign-in details for "Try the demo school" on the sign-in page. Public on purpose: the demo
 * school holds only fake data and its one password is meant to be shared with people trying the product. Says
 * nothing while the demo is off.
 */
@RestController
public class DemoInfoController {

    /** One demo sign-in: the role's key (for its label) and its email. */
    public record DemoLogin(String role, String email) {
    }

    public record DemoInfo(boolean enabled, String schoolCode, String password, List<DemoLogin> logins) {
    }

    /** The roles offered, in the order shown, by the mailbox of each demo sign-in. */
    static final List<String> ROLES = List.of("admin", "principal", "teacher", "accounts", "frontoffice", "parent",
            "student", "librarian", "nurse", "warden", "stores", "security");

    private final DemoInfo info;

    DemoInfoController(@Value("${akshara.demo.enabled:false}") boolean enabled,
            @Value("${akshara.demo.password:}") String password) {
        this.info = enabled && password != null && password.length() >= 10
                ? new DemoInfo(true, DemoDataSeeder.DEMO_CODE, password,
                        ROLES.stream().map(r -> new DemoLogin(r, r + DemoDataSeeder.DEMO_DOMAIN)).toList())
                : new DemoInfo(false, null, null, List.of());
    }

    @GetMapping("/api/public/demo")
    public DemoInfo info() {
        return info;
    }
}
