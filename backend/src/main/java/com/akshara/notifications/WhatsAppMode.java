package com.akshara.notifications;

/**
 * How a school sends its WhatsApp (and SMS) messages to parents. Email is not affected.
 *
 * <ul>
 * <li>{@link #OFF}: phone messages are not sent; the log shows them as skipped. One-time codes still wait on the
 * "Send from your phone" page, because a parent cannot collect a child without one.</li>
 * <li>{@link #OWN_PHONE}: phone messages wait on the "Send from your phone" page, where staff open each one in
 * WhatsApp on their own phone (a wa.me link with the text filled in) and tap Send. Free.</li>
 * <li>{@link #AUTOMATIC}: the dispatcher hands them to the WhatsApp Business API (simulated until a provider is
 * connected).</li>
 * </ul>
 */
public enum WhatsAppMode {
    OFF, OWN_PHONE, AUTOMATIC
}
