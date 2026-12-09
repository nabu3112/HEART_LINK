package com.example.heartlink.common.error;

import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

/** Writes the standard {"error":{"code","message"}} body from servlet filters (before MVC is involved). */
public final class ErrorResponses {
    private ErrorResponses() { }

    /** code and message must not contain quotes or backslashes; callers pass constants. */
    public static void write(HttpServletResponse response, int status, String code, String message,
                             String retryAfterSeconds) throws IOException {
        response.setStatus(status);
        if (retryAfterSeconds != null) {
            response.setHeader("Retry-After", retryAfterSeconds);
        }
        response.setContentType("application/json");
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.getWriter().write("{\"error\":{\"code\":\"" + code + "\",\"message\":\"" + message + "\"}}");
    }
}
