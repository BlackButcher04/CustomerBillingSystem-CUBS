package com.cubs.reporting.print;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Spells a ringgit amount the way the trade layouts print it: "ONE HUNDRED AND THIRTY FIVE ONLY".
 *
 * <p>Kept deliberately narrow - whole ringgit, no sen in the words when the amount has none - because
 * that is what the samples show. Sen are spelled when the amount carries them.</p>
 */
public final class AmountInWords {

    private static final String[] UNITS = {
            "", "ONE", "TWO", "THREE", "FOUR", "FIVE", "SIX", "SEVEN", "EIGHT", "NINE", "TEN",
            "ELEVEN", "TWELVE", "THIRTEEN", "FOURTEEN", "FIFTEEN", "SIXTEEN", "SEVENTEEN",
            "EIGHTEEN", "NINETEEN"};
    private static final String[] TENS = {
            "", "", "TWENTY", "THIRTY", "FORTY", "FIFTY", "SIXTY", "SEVENTY", "EIGHTY", "NINETY"};

    private AmountInWords() {
    }

    /** @return the amount in words, prefixed with the currency, or the plain figure if it is unreadable */
    public static String ringgit(BigDecimal amount) {
        if (amount == null) {
            return "";
        }
        BigDecimal scaled = amount.setScale(2, RoundingMode.HALF_UP);
        long ringgit = scaled.longValue();
        int sen = scaled.subtract(BigDecimal.valueOf(ringgit)).movePointRight(2).intValue();

        StringBuilder words = new StringBuilder("Malaysian Ringgit : ");
        if (ringgit == 0) {
            words.append("ZERO");
        } else {
            words.append(spell(ringgit));
        }
        words.append(" ONLY");
        if (sen > 0) {
            words.setLength(0);
            words.append("Malaysian Ringgit : ");
            words.append(ringgit == 0 ? "ZERO" : spell(ringgit));
            words.append(" AND ").append(spell(sen)).append(" SEN ONLY");
        }
        return words.toString();
    }

    private static String spell(long value) {
        if (value < 20) {
            return UNITS[(int) value];
        }
        if (value < 100) {
            return TENS[(int) (value / 10)] + (value % 10 == 0 ? "" : " " + UNITS[(int) (value % 10)]);
        }
        if (value < 1_000) {
            return UNITS[(int) (value / 100)] + " HUNDRED"
                    + (value % 100 == 0 ? "" : " AND " + spell(value % 100));
        }
        if (value < 1_000_000) {
            return spell(value / 1_000) + " THOUSAND"
                    + (value % 1_000 == 0 ? "" : " " + spell(value % 1_000));
        }
        return spell(value / 1_000_000) + " MILLION"
                + (value % 1_000_000 == 0 ? "" : " " + spell(value % 1_000_000));
    }
}
