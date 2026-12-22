package com.palais.identity.phoneemail;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.net.URI;

@Component
public class PhoneEmailProperties {

    private final boolean enabled;
    private final String clientId;
    private final String callbackUrl;
    private final String freeUntil;
    private final long attemptTtlSeconds;
    private final boolean isProdProfile;
    private final String frontendSuccessUrl;

    public PhoneEmailProperties(
            @Value("${PHONE_EMAIL_ENABLED:false}") boolean enabled,
            @Value("${PHONE_EMAIL_CLIENT_ID:}") String clientId,
            @Value("${PHONE_EMAIL_CALLBACK_URL:}") String callbackUrl,
            @Value("${PHONE_EMAIL_FREE_UNTIL:}") String freeUntil,
            @Value("${PHONE_EMAIL_ATTEMPT_TTL_SECONDS:300}") long attemptTtlSeconds,
            @Value("${spring.profiles.active:local}") String activeProfile,
            @Value("${PHONE_EMAIL_FRONTEND_DONE_URL:/auth/phone-email/done}") String frontendSuccessUrl) {
        this.enabled = enabled;
        this.clientId = clientId != null ? clientId.trim() : "";
        this.callbackUrl = callbackUrl != null ? callbackUrl.trim() : "";
        this.freeUntil = freeUntil != null ? freeUntil.trim() : "";
        this.attemptTtlSeconds = Math.max(60L, Math.min(attemptTtlSeconds, 600L));
        this.isProdProfile = activeProfile != null && activeProfile.contains("prod");
        this.frontendSuccessUrl = frontendSuccessUrl;
    }

    public boolean isEnabled() { return enabled; }
    public String getClientId() { return clientId; }
    public String getCallbackUrl() { return callbackUrl; }
    public String getFreeUntil() { return freeUntil; }
    public long getAttemptTtlSeconds() { return attemptTtlSeconds; }
    public String getFrontendSuccessUrl() { return frontendSuccessUrl; }

    /**
     * Fails closed when enabled with missing, wildcard, or non-HTTPS production callback URL.
     */
    public boolean isConfiguredAndUsable() {
        if (!enabled) return false;
        if (clientId.isEmpty() || callbackUrl.isEmpty()) return false;
        if (callbackUrl.contains("*")) return false;
        try {
            URI uri = URI.create(callbackUrl);
            String scheme = uri.getScheme();
            String host = uri.getHost();
            if (scheme == null || host == null) return false;
            if (isProdProfile && !"https".equalsIgnoreCase(scheme)) return false;
            if (!isProdProfile && !"https".equalsIgnoreCase(scheme) && !"http".equalsIgnoreCase(scheme)) return false;
        } catch (Exception e) {
            return false;
        }
        return true;
    }
}
