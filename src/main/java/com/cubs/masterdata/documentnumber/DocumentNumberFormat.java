package com.cubs.masterdata.documentnumber;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Parses and renders the document-number format stored in {@code number_format}.
 *
 * <p>Seeded formats look like {@code QT-{YYYY}{MM}-{SEQ:4}}. Supported tokens:</p>
 *
 * <pre>
 *   {PREFIX}   the document prefix, e.g. QT
 *   {YYYY}     4-digit year
 *   {YY}       2-digit year
 *   {MM}       2-digit month
 *   {DD}       2-digit day
 *   {SEQ:n}    running number padded to n digits; n defaults to 4
 * </pre>
 *
 * <p>CUBS_09 E-2: "the format must contain a running number segment", and the constraint says the
 * running segment "shall contain at least four (4) digits", so anything less is rejected rather
 * than silently padded.</p>
 */
public final class DocumentNumberFormat {

    public static final int MIN_SEQUENCE_DIGITS = 4;

    private static final Pattern TOKEN = Pattern.compile("\\{([A-Z]+)(?::(\\d{1,2}))?}");
    private static final Set<String> KNOWN = Set.of("PREFIX", "YYYY", "YY", "MM", "DD", "SEQ");

    private DocumentNumberFormat() {
    }

    /** @return every problem with the format; empty when it is usable */
    public static List<String> validate(String format) {
        List<String> problems = new ArrayList<>();

        if (format == null || format.isBlank()) {
            problems.add("The format is required.");
            return problems;
        }

        Matcher matcher = TOKEN.matcher(format);
        boolean hasSequence = false;
        boolean hasUnknown = false;

        while (matcher.find()) {
            String token = matcher.group(1);
            if (!KNOWN.contains(token)) {
                hasUnknown = true;
                continue;
            }
            if ("SEQ".equals(token)) {
                hasSequence = true;
                int digits = matcher.group(2) == null
                        ? MIN_SEQUENCE_DIGITS
                        : Integer.parseInt(matcher.group(2));
                if (digits < MIN_SEQUENCE_DIGITS) {
                    problems.add("The running number needs at least "
                            + MIN_SEQUENCE_DIGITS + " digits.");
                }
            }
        }

        if (hasUnknown) {
            problems.add("The format contains a segment that is not recognised.");
        }
        if (!hasSequence) {
            problems.add("The format must contain a running number segment, for example {SEQ:4}.");
        }
        return problems;
    }

    public static boolean isValid(String format) {
        return validate(format).isEmpty();
    }

    /** Renders the next number. {@code sequence} is the next running value, starting at 1. */
    public static String render(String format, String prefix, LocalDate date, int sequence) {
        Matcher matcher = TOKEN.matcher(format);
        StringBuilder rendered = new StringBuilder();

        while (matcher.find()) {
            String token = matcher.group(1);
            String value = switch (token) {
                case "PREFIX" -> prefix == null ? "" : prefix;
                case "YYYY" -> String.valueOf(date.getYear());
                case "YY" -> String.format(Locale.ROOT, "%02d", date.getYear() % 100);
                case "MM" -> String.format(Locale.ROOT, "%02d", date.getMonthValue());
                case "DD" -> String.format(Locale.ROOT, "%02d", date.getDayOfMonth());
                case "SEQ" -> pad(sequence,
                        matcher.group(2) == null
                                ? MIN_SEQUENCE_DIGITS
                                : Integer.parseInt(matcher.group(2)));
                default -> matcher.group();
            };
            matcher.appendReplacement(rendered, Matcher.quoteReplacement(value));
        }
        matcher.appendTail(rendered);
        return rendered.toString();
    }

    private static String pad(int sequence, int digits) {
        String raw = Integer.toString(Math.max(0, sequence));
        if (raw.length() >= digits) {
            return raw;
        }
        return "0".repeat(digits - raw.length()) + raw;
    }
}
