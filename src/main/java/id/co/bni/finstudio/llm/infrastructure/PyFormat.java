package id.co.bni.finstudio.llm.infrastructure;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Meniru format angka Python agar teks pesan/event sama: {@code str(round(x, n))}. */
final class PyFormat {

    private PyFormat() {}

    /** {@code str(round(2.0, 2))} = "2.0", {@code str(round(3.14159, 1))} = "3.1". */
    static String round(double value, int digits) {
        double rounded = new BigDecimal(value).setScale(digits, RoundingMode.HALF_EVEN).doubleValue();
        return Double.toString(rounded);
    }

    static double secondsSince(long startNanos) {
        return (System.nanoTime() - startNanos) / 1_000_000_000.0;
    }
}
