package com.scaffold.audit.log;

import jakarta.servlet.http.HttpServletRequest;

/** Login events are independent of how (or whether) they are persisted. */
@FunctionalInterface
public interface LoginAudit {
    String EVENT_LOGIN = "LOGIN";
    String EVENT_LOGOUT = "LOGOUT";

    void record(String username, String eventType, boolean success, String message, HttpServletRequest request);
}
