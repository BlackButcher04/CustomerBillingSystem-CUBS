package com.cubs.masterdata.customer;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Parses and renders the customer code format stored in {@code customer_code_setting}.
 *
 * <p>Seeded format is {@code {PREFIX}-{NAME:1}{SEQ:4}}, which renders {@code 300-A0001} for the
 * first customer whose name starts with A. Supported tokens:</p>
 *
 * <pre>
 *   {PREFIX}    the code prefix, e.g. 300 (the prefix is stored already upper-cased)
 *   {PREFIX:n}  the first n characters of the prefix
 *   {NAME}      the first letter of the customer name; a non-letter becomes X
 *   {NAME:n}    the first n letters of the customer name, upper-cased
 *   {SEQ}       running number padded to 4 digits
 *   {SEQ:n}     running number padded to n digits, n at least 4
 * </pre>
 *
 * <p>The running number is counted per rendered group: the text before {@code {SEQ}} (plus the
 * fixed text after it) identifies the group. With the seeded format the group is the first letter
 * of the customer name, so customers beginning with C are C0001, C0002, ... independently of the
 * other letters.</p>
 */
public final class CustomerCodeFormat {

    public static final int MIN_SEQUENCE_DIGITS = 4;
    public static final int MAX_FORMAT_LENGTH = 100;

    private static final Pattern TOKEN = Pattern.compile("\\{([A-Z]+)(?::(\\d{1,2}))?}");
    private static final Set<String> KNOWN = Set.of("PREFIX", "NAME", "SEQ");

    private CustomerCodeFormat() {
    }

    /** @return every problem with the format; empty when it is usable */
    public static List<String> validate(String format) {
        List<String> problems = new ArrayList<>();

        if (format == null || format.isBlank()) {
            problems.add("The format is required.");
            return problems;
        }
        if (format.length() > MAX_FORMAT_LENGTH) {
            problems.add("The format shall not exceed " + MAX_FORMAT_LENGTH + " characters.");
            return problems;
        }

        Matcher matcher = TOKEN.matcher(format);
        boolean hasUnknown = false;
        int sequenceCount = 0;

        while (matcher.find()) {
            String token = matcher.group(1);
            if (!KNOWN.contains(token)) {
                hasUnknown = true;
                continue;
            }
            String rawDigits = matcher.group(2);
            switch (token) {
                case "SEQ" -> {
                    sequenceCount++;
                    int digits = rawDigits == null
                            ? MIN_SEQUENCE_DIGITS
                            : Integer.parseInt(rawDigits);
                    if (digits < MIN_SEQUENCE_DIGITS) {
                        problems.add("The running number needs at least "
                                + MIN_SEQUENCE_DIGITS + " digits.");
                    }
                }
                case "NAME", "PREFIX" -> {
                    if (rawDigits != null && Integer.parseInt(rawDigits) < 1) {
                        problems.add("The " + ("NAME".equals(token) ? "name" : "prefix")
                                + " segment needs at least 1 character.");
                    }
                }
                default -> {
                }
            }
        }

        if (hasUnknown) {
            problems.add("The format contains a segment that is not recognised.");
        }
        // Reject stray braces so a typo like {SEQ:4 does not render literally and silently.
        String withoutTokens = TOKEN.matcher(format).replaceAll("");
        if (withoutTokens.indexOf('{') >= 0 || withoutTokens.indexOf('}') >= 0) {
            problems.add("The format contains a stray brace.");
        }
        if (sequenceCount == 0) {
            problems.add("The format must contain a running number segment, for example {SEQ:4}.");
        } else if (sequenceCount > 1) {
            problems.add("The format must contain exactly one running number segment.");
        }
        return problems;
    }

    public static boolean isValid(String format) {
        return validate(format).isEmpty();
    }

    /** Renders the code. {@code sequence} is the running value that was chosen, starting at 1. */
    public static String render(String format, String prefix, String customerName, int sequence) {
        Matcher matcher = TOKEN.matcher(format);
        StringBuilder rendered = new StringBuilder();

        while (matcher.find()) {
            String value = tokenValue(matcher.group(1), matcher.group(2), prefix, customerName, sequence);
            matcher.appendReplacement(rendered, Matcher.quoteReplacement(value));
        }
        matcher.appendTail(rendered);
        return rendered.toString();
    }

    /**
     * Returns the running value after the highest one already used in this code's group. Every
     * stored code is considered, including codes of inactive customers and codes typed in by
     * hand, so the generator never hands out a code that collides with one already recorded.
     */
    public static int nextSequence(String format, String prefix, String customerName,
                                   Collection<String> existingCodes) {
        String before = renderSide(format, prefix, customerName, false);
        String after = renderSide(format, prefix, customerName, true);

        int highest = 0;
        if (existingCodes == null) {
            return 1;
        }
        for (String code : existingCodes) {
            if (code == null) {
                continue;
            }
            String candidate = code.trim().toUpperCase(Locale.ROOT);
            if (candidate.length() <= before.length() + after.length()) {
                continue;
            }
            if (!candidate.startsWith(before) || !candidate.endsWith(after)) {
                continue;
            }
            String middle = candidate.substring(before.length(),
                    candidate.length() - after.length());
            if (middle.isEmpty() || middle.length() > 9 || !decimal(middle)) {
                continue;
            }
            highest = Math.max(highest, Integer.parseInt(middle));
        }
        return highest + 1;
    }

    /** The text the group is identified by: everything before {@code {SEQ}}. */
    public static String groupStart(String format, String prefix, String customerName) {
        return renderSide(format, prefix, customerName, false);
    }

    /** The text after {@code {SEQ}}, usually empty. */
    public static String groupEnd(String format, String prefix, String customerName) {
        return renderSide(format, prefix, customerName, true);
    }

    private static String renderSide(String format, String prefix, String customerName,
                                     boolean afterSequence) {
        Matcher matcher = TOKEN.matcher(format);
        StringBuilder rendered = new StringBuilder();
        boolean passedSequence = false;
        int literalStart = 0;

        while (matcher.find()) {
            // Literal text between tokens belongs to the side it sits on: before the running
            // number segment or after it.
            String literal = format.substring(literalStart, matcher.start());
            literalStart = matcher.end();
            if (afterSequence == passedSequence) {
                rendered.append(literal);
            }
            String token = matcher.group(1);
            if ("SEQ".equals(token)) {
                passedSequence = true;
                continue;
            }
            if (passedSequence == afterSequence) {
                rendered.append(tokenValue(token, matcher.group(2), prefix, customerName, 1));
            }
        }
        if (afterSequence == passedSequence) {
            rendered.append(format.substring(literalStart));
        }
        return rendered.toString();
    }

    private static String tokenValue(String token, String rawDigits, String prefix,
                                     String customerName, int sequence) {
        int digits = rawDigits == null ? -1 : Integer.parseInt(rawDigits);
        return switch (token) {
            case "PREFIX" -> {
                String value = prefix == null ? "" : prefix.trim().toUpperCase(Locale.ROOT);
                int length = digits < 0 ? value.length() : Math.min(digits, value.length());
                yield length <= 0 ? "" : value.substring(0, length);
            }
            case "NAME" -> {
                String value = normaliseName(customerName);
                int length = digits < 0 ? 1 : Math.min(digits, value.length());
                yield length <= 0 ? "" : value.substring(0, length);
            }
            case "SEQ" -> pad(sequence, digits < 0 ? MIN_SEQUENCE_DIGITS : digits);
            default -> "";
        };
    }

    /**
     * The customer name as it appears in a code: trimmed, upper-cased, and with a leading
     * non-letter replaced by X, so a name starting with a digit or symbol still lands in a
     * letter group the format can count.
     */
    private static String normaliseName(String customerName) {
        if (customerName == null) {
            return "";
        }
        String upper = customerName.trim().toUpperCase(Locale.ROOT);
        if (upper.isEmpty()) {
            return upper;
        }
        char first = upper.charAt(0);
        if (first < 'A' || first > 'Z') {
            upper = 'X' + upper.substring(1);
        }
        return upper;
    }

    private static boolean decimal(String value) {
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c < '0' || c > '9') {
                return false;
            }
        }
        return true;
    }

    private static String pad(int sequence, int digits) {
        String raw = Integer.toString(Math.max(0, sequence));
        if (raw.length() >= digits) {
            return raw;
        }
        return "0".repeat(digits - raw.length()) + raw;
    }
}
