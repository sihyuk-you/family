package com.family.platform.common;

public final class PhoneNumberFormatter {

    private PhoneNumberFormatter() {
    }

    public static String normalize(String rawPhone) {
        String digits = digitsOnly(rawPhone);
        if (digits.isEmpty()) {
            return "";
        }

        if (digits.startsWith("02")) {
            String limited = limitLength(digits, 10);
            return formatSeoulNumber(limited);
        }

        String limited = limitLength(digits, 11);
        if (limited.startsWith("1") && limited.length() <= 8) {
            return formatServiceNumber(limited);
        }

        return formatGeneralNumber(limited);
    }

    private static String digitsOnly(String rawPhone) {
        if (rawPhone == null || rawPhone.isBlank()) {
            return "";
        }

        StringBuilder digits = new StringBuilder(rawPhone.length());
        for (int i = 0; i < rawPhone.length(); i += 1) {
            char ch = rawPhone.charAt(i);
            if (Character.isDigit(ch)) {
                digits.append(ch);
            }
        }
        return digits.toString();
    }

    private static String limitLength(String value, int maxLength) {
        if (value.length() <= maxLength) {
            return value;
        }
        return value.substring(0, maxLength);
    }

    private static String formatSeoulNumber(String digits) {
        if (digits.length() <= 2) {
            return digits;
        }
        if (digits.length() <= 5) {
            return joinWithDash(digits.substring(0, 2), digits.substring(2));
        }
        if (digits.length() <= 9) {
            return joinWithDash(digits.substring(0, 2), digits.substring(2, 5), digits.substring(5));
        }
        return joinWithDash(digits.substring(0, 2), digits.substring(2, 6), digits.substring(6));
    }

    private static String formatServiceNumber(String digits) {
        if (digits.length() <= 4) {
            return digits;
        }
        return joinWithDash(digits.substring(0, 4), digits.substring(4));
    }

    private static String formatGeneralNumber(String digits) {
        if (digits.length() <= 3) {
            return digits;
        }
        if (digits.length() <= 7) {
            return joinWithDash(digits.substring(0, 3), digits.substring(3));
        }
        if (digits.length() <= 10) {
            return joinWithDash(digits.substring(0, 3), digits.substring(3, 6), digits.substring(6));
        }
        return joinWithDash(digits.substring(0, 3), digits.substring(3, 7), digits.substring(7));
    }

    private static String joinWithDash(String first, String second) {
        return first + "-" + second;
    }

    private static String joinWithDash(String first, String second, String third) {
        return first + "-" + second + "-" + third;
    }
}
