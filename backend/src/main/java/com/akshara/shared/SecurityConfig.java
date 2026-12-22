package com.akshara.shared;

import java.io.IOException;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

import jakarta.servlet.http.HttpServletResponse;

import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.firewall.RequestRejectedHandler;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter;

@Configuration(proxyBeanMethods = false)
@EnableMethodSecurity
public class SecurityConfig {

    static final String[] PUBLIC_POSTS = {
        "/api/public/signup", "/api/auth/login", "/api/auth/refresh", "/api/auth/logout", "/api/platform/auth/login",
        "/api/platform/auth/refresh", "/api/platform/auth/logout",
        "/api/public/payments/webhook/*", "/api/public/billing/webhook/*", "/api/auth/password-reset",
        "/api/auth/password-reset/confirm"
    };

    /** The public admissions enquiry form of a school (no sign-in; rate-limited by the admissions module). */
    static final String PUBLIC_ADMISSION_INFO = "/api/public/schools/*/admission-info";
    /** A school's current privacy notice, readable by anyone (parents read it before they sign in or enquire). */
    static final String PUBLIC_PRIVACY_NOTICE = "/api/public/schools/*/privacy-notice";
    static final String PUBLIC_ENQUIRIES = "/api/public/schools/*/enquiries";
    /**
     * A school vehicle's GPS device posting its position (no sign-in; the vehicle's device token is checked and rate
     * limited by the transport module).
     */
    static final String PUBLIC_VEHICLE_POSITIONS = "/api/public/transport/vehicles/*/positions";

    /** The plan catalogue, shown on the sign-up page before the school has an account. */
    static final String PUBLIC_PLANS = "/api/public/plans";

    /** The shared demo school's sign-in details (fake data only), for the sign-in page; empty while the demo is off. */
    static final String PUBLIC_DEMO = "/api/public/demo";

    /** Checks a certificate by the token in its QR code (no sign-in; rate-limited by the certificates module). */
    static final String PUBLIC_VERIFY = "/api/public/verify/*";

    /** Web only: the one-off "migrate" task runs without a web server, so there is no HttpSecurity to build from. */
    @Bean
    @ConditionalOnWebApplication
    SecurityFilterChain api(HttpSecurity http, JwtDecoder jwtDecoder) throws Exception {
        http
                .csrf(csrf -> csrf.disable()) // bearer tokens; the refresh cookie is SameSite=Strict and Origin-checked
                .cors(cors -> cors.disable()) // the web app calls the API through its own origin
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .headers(h -> h
                        .contentSecurityPolicy(csp -> csp.policyDirectives("default-src 'none'; frame-ancestors 'none'"))
                        .referrerPolicy(r -> r.policy(ReferrerPolicyHeaderWriter.ReferrerPolicy.NO_REFERRER)))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.POST, PUBLIC_POSTS).permitAll()
                        .requestMatchers(HttpMethod.GET, PUBLIC_ADMISSION_INFO).permitAll()
                        .requestMatchers(HttpMethod.GET, PUBLIC_PRIVACY_NOTICE).permitAll()
                        .requestMatchers(HttpMethod.POST, PUBLIC_ENQUIRIES).permitAll()
                        .requestMatchers(HttpMethod.POST, PUBLIC_VEHICLE_POSITIONS).permitAll()
                        .requestMatchers(HttpMethod.GET, PUBLIC_VERIFY).permitAll()
                        .requestMatchers(HttpMethod.GET, PUBLIC_PLANS).permitAll()
                        .requestMatchers(HttpMethod.GET, PUBLIC_DEMO).permitAll()
                        .requestMatchers("/actuator/health", "/actuator/health/**", "/actuator/info").permitAll()
                        .requestMatchers("/api/platform/**").hasAuthority(Permissions.PLATFORM_ADMIN)
                        .requestMatchers("/api/**").authenticated()
                        .anyRequest().denyAll())
                .oauth2ResourceServer(rs -> rs
                        .jwt(jwt -> jwt.decoder(jwtDecoder).jwtAuthenticationConverter(converter()))
                        .authenticationEntryPoint(entryPoint())
                        .accessDeniedHandler(deniedHandler()))
                .exceptionHandling(e -> e.authenticationEntryPoint(entryPoint()).accessDeniedHandler(deniedHandler()))
                .addFilterAfter(new TenantContextFilter(), BearerTokenAuthenticationFilter.class);
        return http.build();
    }

    /**
     * A request the firewall refuses (e.g. a path with ";", an encoded "/" or "%"), answered as a 400 problem here.
     * The default handler calls sendError, whose error dispatch has no bearer token and so came back as a 401 that
     * made the web app think the session had ended. Nothing is let through: the request is still refused.
     */
    @Bean
    RequestRejectedHandler requestRejectedHandler() {
        return (request, response, ex) -> writeProblem(response, HttpStatus.BAD_REQUEST, "Bad request",
                "The request could not be read.");
    }

    /** Verifies the token, then refuses one whose sign-in session has been signed out. */
    @Bean
    JwtDecoder jwtDecoder(JwtService jwtService, SignedOutSessions signedOut) {
        JwtDecoder decoder = jwtService.decoder();
        return token -> {
            Jwt jwt = decoder.decode(token);
            String sid = jwt.getClaimAsString(JwtService.CLAIM_SESSION);
            if (sid != null) {
                UUID sessionId;
                try {
                    sessionId = UUID.fromString(sid);
                } catch (IllegalArgumentException e) {
                    throw new BadJwtException("The token's session id is not valid.");
                }
                if (signedOut.isSignedOut(sessionId, Instant.now())) {
                    throw new BadJwtException("This session has been signed out.");
                }
            }
            return jwt;
        };
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return Argon2PasswordEncoder.defaultsForSpringSecurity_v5_8();
    }

    private static JwtAuthenticationConverter converter() {
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(jwt -> {
            List<String> permissions = jwt.getClaimAsStringList(JwtService.CLAIM_PERMISSIONS);
            Collection<GrantedAuthority> authorities = permissions == null ? List.of()
                    : permissions.stream().map(p -> (GrantedAuthority) new SimpleGrantedAuthority(p)).toList();
            return authorities;
        });
        return converter;
    }

    private static AuthenticationEntryPoint entryPoint() {
        return (request, response, ex) -> writeProblem(response, HttpStatus.UNAUTHORIZED, "Sign in required",
                "Your session has ended or is missing. Sign in again.");
    }

    private static AccessDeniedHandler deniedHandler() {
        return (request, response, ex) -> writeProblem(response, HttpStatus.FORBIDDEN, "Not allowed",
                "You do not have permission to do this.");
    }

    private static void writeProblem(HttpServletResponse response, HttpStatus status, String title, String detail)
            throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.getWriter().write("{\"type\":\"about:blank\",\"title\":\"" + title + "\",\"status\":"
                + status.value() + ",\"detail\":\"" + detail + "\"}");
    }
}
