package net.bowlmc.duels.domain;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.util.Locale;
import java.util.OptionalLong;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Cantidades de coins: "2500", "2.500", "10k", "1,5m". Sin decimales sueltos: "1.5" no vale. */
public final class Amounts {
    /** Tope por apuesta, muy por debajo de donde un double pierde precision. */
    public static final long MAX = 1_000_000_000_000L;
    private static final Pattern PLAIN = Pattern.compile("\\d{1,15}");
    private static final Pattern GROUPED = Pattern.compile("\\d{1,3}([.,])\\d{3}(\\1\\d{3})*");
    private static final Pattern SUFFIXED = Pattern.compile("(\\d{1,9})(?:[.,](\\d{1,3}))?([km])");

    private Amounts() {
    }

    /** Vacio si no se entiende, si no es un numero entero de coins o si pasa del tope. */
    public static OptionalLong parse(String text) {
        String s = text.trim().toLowerCase(Locale.ROOT).replace("$", "").replace(" ", "");
        long value;
        Matcher m = SUFFIXED.matcher(s);
        if (PLAIN.matcher(s).matches()) {
            value = Long.parseLong(s);
        } else if (GROUPED.matcher(s).matches()) {
            String digits = s.replaceAll("[.,]", "");
            if (digits.length() > 15) {
                return OptionalLong.empty();
            }
            value = Long.parseLong(digits);
        } else if (m.matches()) {
            BigDecimal n = new BigDecimal(m.group(1) + "." + (m.group(2) == null ? "0" : m.group(2)))
                    .multiply(BigDecimal.valueOf(m.group(3).equals("k") ? 1_000 : 1_000_000));
            value = n.longValueExact();
        } else {
            return OptionalLong.empty();
        }
        return value > MAX ? OptionalLong.empty() : OptionalLong.of(value);
    }

    public static String format(long coins) {
        return NumberFormat.getIntegerInstance(Locale.GERMANY).format(coins);
    }
}
