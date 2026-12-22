package com.akshara.notifications;

/**
 * Where a message is in its life: waiting to be sent, handed to a provider, given up on, recorded by the simulator
 * instead of being sent (no provider is connected), deliberately not sent (no longer needed), or waiting for a member
 * of staff to send it from their own phone ({@link WhatsAppMode#OWN_PHONE}).
 */
public enum MessageStatus {
    QUEUED, SENT, FAILED, SIMULATED, SKIPPED, READY
}
