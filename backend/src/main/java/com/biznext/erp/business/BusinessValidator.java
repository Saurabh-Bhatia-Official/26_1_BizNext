package com.biznext.erp.business;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Shared validation and normalization helpers for business workspace fields.
 */
public final class BusinessValidator {
    private static final String GSTIN_CHARSET = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ";
    private static final Pattern INDIAN_PHONE_PATTERN = Pattern.compile("^[6-9][0-9]{9}$");
    private static final Pattern EMAIL_PATTERN =
            Pattern.compile("^[^@\\s]+@(?:[A-Za-z0-9-]+\\.)+[A-Za-z]{2,}$");
    private static final Pattern GSTIN_PATTERN =
            Pattern.compile("^[0-9]{2}[A-Z]{5}[0-9]{4}[A-Z][1-9A-Z]Z[0-9A-Z]$");

    private BusinessValidator() {}

    /**
     * Validates a mandatory 10-digit Indian mobile number starting with 6, 7, 8, or 9.
     * Rejects alphabets, spaces, and special characters.
     */
    public static String validatePhone(String value) {
        if (value == null || value.trim().isEmpty()) {
            return "Phone number is required.";
        }
        if (!INDIAN_PHONE_PATTERN.matcher(value).matches()) {
            return "Please enter a valid 10-digit Indian mobile number starting with 6, 7, 8, or 9.";
        }
        return null;
    }

    /**
     * Validates a mandatory official email address.
     */
    public static String validateEmail(String value) {
        if (value == null || value.trim().isEmpty()) {
            return "Official email address is required.";
        }
        if (!EMAIL_PATTERN.matcher(value.trim()).matches()) {
            return "Please enter a valid email address.";
        }
        return null;
    }

    /**
     * Validates a mandatory 15-character Indian GSTIN including state code, PAN,
     * entity number, default character 'Z', and Luhn mod-36 checksum.
     */
    public static String validateGstin(String value) {
        if (value == null || value.trim().isEmpty()) {
            return "GST number is required.";
        }
        String gstin = normalizeGstin(value);
        if (gstin.length() != 15) {
            return "GST number must be exactly 15 characters.";
        }
        if (!GSTIN_PATTERN.matcher(gstin).matches()) {
            return "Please enter a valid 15-character GSTIN (e.g. 27AAPFU0939F1ZV).";
        }
        if (!isValidStateCode(gstin.substring(0, 2))) {
            return "GSTIN contains an invalid Indian state code.";
        }
        if (!isValidChecksum(gstin)) {
            return "GSTIN checksum is invalid. Please check the number.";
        }
        return null;
    }

    public static String normalizeGstin(String value) {
        return value == null ? "" : value.trim().toUpperCase(Locale.ROOT);
    }

    private static boolean isValidStateCode(String codeStr) {
        int code = Integer.parseInt(codeStr);
        return (code >= 1 && code <= 38) || code == 97 || code == 99;
    }

    private static boolean isValidChecksum(String gstin) {
        int sum = 0;
        for (int i = 0; i < 14; i++) {
            int codePoint = GSTIN_CHARSET.indexOf(gstin.charAt(i));
            if (codePoint < 0) {
                return false;
            }
            int factor = (i % 2 == 0) ? 1 : 2;
            int product = codePoint * factor;
            int digit = (product / 36) + (product % 36);
            sum += digit;
        }
        int checkCodePoint = (36 - (sum % 36)) % 36;
        return gstin.charAt(14) == GSTIN_CHARSET.charAt(checkCodePoint);
    }
}
