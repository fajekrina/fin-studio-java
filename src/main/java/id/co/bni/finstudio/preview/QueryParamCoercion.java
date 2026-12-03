package id.co.bni.finstudio.preview;

import java.math.BigInteger;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Konversi nilai query string override data dummy, meniru Python:
 * {@code true/false} (case-insensitive) → boolean; hanya digit → integer; bisa {@code float()} → double; selain itu string.
 * Contoh: {@code -5} tidak lolos {@code isdigit()} sehingga menjadi {@code -5.0}.
 */
public final class QueryParamCoercion {

    private static final Pattern DIGITS = Pattern.compile("\\d+");
    /** Format yang diterima {@code float()} Python (termasuk garis bawah di antara digit). */
    private static final Pattern PY_FLOAT = Pattern.compile(
            "[+-]?((\\d(_?\\d)*)?\\.?\\d(_?\\d)*|\\d(_?\\d)*\\.)([eE][+-]?\\d(_?\\d)*)?");

    private QueryParamCoercion() {}

    public static Object coerce(String value) {
        String lower = value.toLowerCase(Locale.ROOT);
        if (lower.equals("true") || lower.equals("false")) {
            return lower.equals("true");
        }
        if (DIGITS.matcher(value).matches()) {
            try {
                return Long.parseLong(value);
            } catch (NumberFormatException tooLarge) {
                return new BigInteger(value);
            }
        }
        Double asFloat = pythonFloat(value);
        return asFloat != null ? asFloat : value;
    }

    private static Double pythonFloat(String value) {
        String s = value.strip().toLowerCase(Locale.ROOT);
        String unsigned = s.startsWith("+") || s.startsWith("-") ? s.substring(1) : s;
        boolean negative = s.startsWith("-");
        switch (unsigned) {
            case "inf", "infinity":
                return negative ? Double.NEGATIVE_INFINITY : Double.POSITIVE_INFINITY;
            case "nan":
                return Double.NaN;
            default:
                break;
        }
        if (!PY_FLOAT.matcher(s).matches()) {
            return null;
        }
        return Double.parseDouble(s.replace("_", ""));
    }
}
