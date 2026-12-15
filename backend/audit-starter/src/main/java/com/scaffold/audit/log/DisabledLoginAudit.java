package com.scaffold.audit.log;

import jakarta.servlet.http.HttpServletRequest;

final class DisabledLoginAudit implements LoginAudit {
    @Override
    public void record(String username, String eventType, boolean success, String message, HttpServletRequest request) {
        // Auditing is explicitly disabled; authentication still runs.
    }
}
