package com.scaffold.user.log;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = AuditEnabled.PROPERTY, havingValue = "false")
final class DisabledLoginAudit implements LoginAudit {
    @Override
    public void record(String username, String eventType, boolean success, String message, HttpServletRequest request) {
        // Auditing is explicitly disabled; authentication still runs.
    }
}
