package com.audit.util;

import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Utility for masking sensitive data in logs and responses.
 */
public final class SensitiveDataMasker {

    private SensitiveDataMasker() {
        // Utility class
    }

    /**
     * Fields that should be masked in logs.
     */
    private static final Set<String> SENSITIVE_FIELDS = Set.of(
            "password",
            "secret",
            "token",
            "apiKey",
            "api_key",
            "authorization",
            "creditCard",
            "credit_card",
            "cardNumber",
            "card_number",
            "cvv",
            "ssn",
            "socialSecurityNumber"
    );

    /**
     * Email pattern for partial masking.
     */
    private static final Pattern EMAIL_PATTERN = Pattern.compile(
            "^(.{2})(.*)(@.*)$"
    );

    /**
     * Mask a single value if it's sensitive.
     */
    public static String maskValue(String fieldName, Object value) {
        if (value == null) {
            return null;
        }
        
        String stringValue = value.toString();
        
        if (isSensitiveField(fieldName)) {
            return "***MASKED***";
        }
        
        return stringValue;
    }

    /**
     * Check if field name indicates sensitive data.
     */
    public static boolean isSensitiveField(String fieldName) {
        if (fieldName == null) {
            return false;
        }
        String lowerFieldName = fieldName.toLowerCase();
        return SENSITIVE_FIELDS.stream()
                .anyMatch(sensitive -> lowerFieldName.contains(sensitive.toLowerCase()));
    }

    /**
     * Mask email address: jo**@example.com
     */
    public static String maskEmail(String email) {
        if (email == null || email.isBlank()) {
            return email;
        }
        
        var matcher = EMAIL_PATTERN.matcher(email);
        if (matcher.matches()) {
            String prefix = matcher.group(1);
            String domain = matcher.group(3);
            return prefix + "***" + domain;
        }
        
        return email;
    }

    /**
     * Mask IP address: 192.168.xxx.xxx
     */
    public static String maskIp(String ip) {
        if (ip == null || ip.isBlank()) {
            return ip;
        }
        
        String[] parts = ip.split("\\.");
        if (parts.length == 4) {
            return parts[0] + "." + parts[1] + ".xxx.xxx";
        }
        
        // IPv6 or other format - mask last half
        if (ip.length() > 8) {
            return ip.substring(0, ip.length() / 2) + "***";
        }
        
        return ip;
    }

    /**
     * Mask UUID: only show first and last 4 chars.
     */
    public static String maskUuid(String uuid) {
        if (uuid == null || uuid.length() < 8) {
            return uuid;
        }
        return uuid.substring(0, 4) + "..." + uuid.substring(uuid.length() - 4);
    }

    /**
     * Recursively mask sensitive fields in a Map.
     */
    public static Map<String, Object> maskSensitiveFields(Map<String, Object> data) {
        if (data == null) {
            return null;
        }
        
        data.forEach((key, value) -> {
            if (value instanceof String && isSensitiveField(key)) {
                data.put(key, "***MASKED***");
            } else if (value instanceof Map) {
                @SuppressWarnings("unchecked")
                Map<String, Object> nested = (Map<String, Object>) value;
                maskSensitiveFields(nested);
            }
        });
        
        return data;
    }
}
