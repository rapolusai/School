package com.akshara.platform;

public enum TenantStatus {
    /**
     * TRIAL and ACTIVE work fully; PAST_DUE works fully with a payment banner; READ_ONLY is a school whose subscription
     * lapsed: people sign in and see everything, but nothing can be changed until it is paid; SUSPENDED (by the Super
     * Admin) cannot sign in at all.
     */
    TRIAL, ACTIVE, PAST_DUE, READ_ONLY, SUSPENDED;

    /** Whether people at the school may sign in. */
    public boolean allowsSignIn() {
        return this != SUSPENDED;
    }

    /** Whether people at the school may change anything (a READ_ONLY school may only pay its subscription). */
    public boolean allowsChanges() {
        return this != READ_ONLY && this != SUSPENDED;
    }
}
