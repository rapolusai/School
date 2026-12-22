package com.akshara.billing;

import java.util.List;
import java.util.Map;
import java.util.Set;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import com.akshara.platform.TenantDirectory;
import com.akshara.platform.TenantStatus;
import com.akshara.platform.TenantView;
import com.akshara.shared.ApiException;
import com.akshara.shared.CurrentUser;
import com.akshara.shared.TenantContext;

/**
 * A READ_ONLY school (its subscription lapsed) can sign in and read everything, but every change is refused with
 * {@code 403} and problem type {@value #TYPE}, except what it needs to pay and carry on: billing, signing in and out,
 * its own password, language and privacy choices. Platform admins are never stopped.
 */
@Component
class ReadOnlyGate implements HandlerInterceptor {

    static final String TYPE = "urn:akshara:problem:school-read-only";

    private static final Set<String> READS = Set.of("GET", "HEAD", "OPTIONS");

    /** Paths a read-only school may still change, matched as prefixes. */
    private static final List<String> ALLOWED = List.of("/api/billing/", "/api/auth/", "/api/me/preferences",
            "/api/me/privacy");

    private final TenantDirectory tenants;

    ReadOnlyGate(TenantDirectory tenants) {
        this.tenants = tenants;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (READS.contains(request.getMethod()) || TenantContext.current().isEmpty() || CurrentUser.isPlatformAdmin()) {
            return true;
        }
        String path = request.getRequestURI().substring(request.getContextPath().length());
        if (ALLOWED.stream().anyMatch(path::startsWith)) {
            return true;
        }
        TenantView school = tenants.findById(TenantContext.require()).orElse(null);
        if (school == null || school.status() != TenantStatus.READ_ONLY) {
            return true;
        }
        throw new ApiException(HttpStatus.FORBIDDEN, "Read-only",
                "The school's subscription has lapsed, so the app is read-only: you can see everything, but nothing "
                        + "can be changed until the subscription is paid. The School Admin can pay from Billing.",
                Map.of(), TYPE, Map.of("status", school.status().name()));
    }

    /** Puts the check in front of every API endpoint. */
    @Configuration(proxyBeanMethods = false)
    static class Registration implements WebMvcConfigurer {

        private final ReadOnlyGate gate;

        Registration(ReadOnlyGate gate) {
            this.gate = gate;
        }

        @Override
        public void addInterceptors(InterceptorRegistry registry) {
            registry.addInterceptor(gate).addPathPatterns("/api/**");
        }
    }
}
