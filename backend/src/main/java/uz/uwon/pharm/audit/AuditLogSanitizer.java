package uz.uwon.pharm.audit;

import java.util.regex.Pattern;

final class AuditLogSanitizer {
    private static final Pattern SENSITIVE_JSON = Pattern.compile(
            "(\"(?:password|currentPassword|newPassword|refreshToken|accessToken|token)\"\\s*:\\s*\")(.*?)(\")",
            Pattern.CASE_INSENSITIVE
    );
    private static final int MAX_BODY = 4000;
    private static final int MAX_TEXT = 1000;

    private AuditLogSanitizer() {
    }

    static String body(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String sanitized = SENSITIVE_JSON.matcher(raw).replaceAll("$1***$3");
        return truncate(sanitized, MAX_BODY);
    }

    static String truncate(String value, int max) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        return trimmed.length() <= max ? trimmed : trimmed.substring(0, max);
    }

    static String truncate(String value) {
        return truncate(value, MAX_TEXT);
    }
}
