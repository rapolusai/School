package com.akshara.identity;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.akshara.audit.AuditService;
import com.akshara.shared.ApiException;
import com.akshara.shared.SignedOutSessions;
import com.akshara.shared.TenantContext;

/**
 * Creates roles and people inside the current school. Callers hash passwords before calling in, so slow hashing never
 * holds a database connection.
 */
@Service
public class UserService {

    private final UserRepository users;
    private final RoleRepository roles;
    private final AuditService audit;
    private final RefreshTokenRepository tokens;
    private final SignedOutSessions signedOut;

    public UserService(UserRepository users, RoleRepository roles, AuditService audit,
            RefreshTokenRepository tokens, SignedOutSessions signedOut) {
        this.signedOut = signedOut;
        this.users = users;
        this.roles = roles;
        this.audit = audit;
        this.tokens = tokens;
    }

    /** Seeds the standard roles for a brand-new school. Runs inside the caller's transaction. */
    @Transactional(propagation = Propagation.MANDATORY)
    public List<Role> createDefaultRoles() {
        TenantContext.require();
        return roles.saveAll(RoleCatalog.DEFAULTS.stream()
                .map(t -> new Role(t.code(), t.name(), t.permissions(), true))
                .toList());
    }

    /** The current school's active people who hold the role (for example its School Admins), by name. */
    @Transactional(readOnly = true)
    public List<UserSummary> activeWithRole(String roleCode) {
        TenantContext.require();
        return users.findAllWithRoles().stream()
                .filter(UserAccount::isActive)
                .filter(u -> u.roleCodes().contains(roleCode))
                .map(UserSummary::of)
                .toList();
    }

    /** Adds a person to the current school and records it in the audit trail. */
    @Transactional
    public UserAccount createUser(String name, String email, String passwordHash, Collection<String> roleCodes,
            AuditService.Actor actor) {
        TenantContext.require();
        String cleanEmail = email.trim();
        if (users.existsByEmail(cleanEmail)) {
            throw ApiException.conflict("Someone in this school already uses that email.", "email");
        }
        Set<String> codes = new TreeSet<>(roleCodes);
        List<Role> found = roles.findByCodeIn(codes);
        if (found.size() != codes.size()) {
            Set<String> unknown = new TreeSet<>(codes);
            found.forEach(r -> unknown.remove(r.getCode()));
            throw ApiException.badRequest("Unknown role: " + String.join(", ", unknown) + ".", "roles");
        }
        UserAccount user = users.save(new UserAccount(cleanEmail, name.trim(), passwordHash, Set.copyOf(found)));
        Map<String, Object> details = Map.of("email", cleanEmail, "roles", List.copyOf(codes));
        if (actor == null) {
            audit.record("user.created", "user", user.getId(), details);
        } else {
            audit.record(actor, "user.created", "user", user.getId(), details);
        }
        return user;
    }

    /**
     * Adds a person who cannot sign in yet: the account has no password (see {@link UserAccount#NO_PASSWORD}) until a
     * School Admin sets one. Used for staff brought in from a spreadsheet, so no password is ever generated or shown.
     */
    @Transactional
    public UserAccount createUserWithoutPassword(String name, String email, Collection<String> roleCodes,
            AuditService.Actor actor) {
        return createUser(name, email, UserAccount.NO_PASSWORD, roleCodes, actor);
    }

    /**
     * Sets a new password (already hashed by the caller) for a person of the current school and ends their open
     * sessions. The audit trail records that it happened, never the password.
     */
    @Transactional
    public void setPassword(UUID userId, String passwordHash, Map<String, ?> details, AuditService.Actor actor) {
        TenantContext.require();
        if (!UserAccount.hasPassword(passwordHash)) {
            throw new IllegalArgumentException("A password hash is required");
        }
        UserAccount user = users.findById(userId).orElseThrow(() -> ApiException.notFound("User"));
        user.changePasswordHash(passwordHash);
        users.flush();
        endSessions(userId);
        if (actor == null) {
            audit.record("user.password_set", "user", userId, details);
        } else {
            audit.record(actor, "user.password_set", "user", userId, details);
        }
    }

    /**
     * For the shared demo school: gives every sign-in of the current school whose email ends with {@code emailSuffix}
     * the new password hash when {@code stillCurrent} says its hash is not for the current demo password. Returns how
     * many changed. Their open sessions end.
     */
    @Transactional
    public int alignPasswords(String emailSuffix, java.util.function.Predicate<String> stillCurrent, String newHash,
            AuditService.Actor actor) {
        TenantContext.require();
        int changed = 0;
        for (UserAccount user : users.findAll()) {
            if (user.getEmail() == null || !user.getEmail().endsWith(emailSuffix)
                    || !UserAccount.hasPassword(user.getPasswordHash()) || stillCurrent.test(user.getPasswordHash())) {
                continue;
            }
            user.changePasswordHash(newHash);
            endSessions(user.getId());
            audit.record(actor, "user.password_set", "user", user.getId(), Map.of("demo", true));
            changed++;
        }
        users.flush();
        return changed;
    }

    /**
     * Stops a person of the current school signing in (for example when they leave) and ends their open sessions.
     * The account and everything it did stay on record. Returns false when the account was already disabled.
     */
    @Transactional
    public boolean disableUser(UUID userId, Map<String, ?> details, AuditService.Actor actor) {
        TenantContext.require();
        UserAccount user = users.findById(userId).orElseThrow(() -> ApiException.notFound("User"));
        if (!user.disable()) {
            return false;
        }
        users.flush();
        endSessions(userId);
        if (actor == null) {
            audit.record("user.disabled", "user", userId, details);
        } else {
            audit.record(actor, "user.disabled", "user", userId, details);
        }
        return true;
    }

    /** Ends every open session of the person: no refresh, and their access tokens stop working at once. */
    private void endSessions(UUID userId) {
        Instant now = Instant.now();
        tokens.openFamiliesOf(userId).forEach(family -> signedOut.signOut(family, now));
        tokens.revokeAllOf(userId, now);
    }
}
