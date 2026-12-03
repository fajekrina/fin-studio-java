package id.co.bni.finstudio.common.mention;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Setara {@code common/mention_parser.py}. */
public final class MentionParser {

    private static final Pattern MENTION = Pattern.compile("@([a-z_][a-z0-9_]*)");

    private MentionParser() {}

    /** Mention unik sesuai urutan kemunculan, dicari pada teks yang sudah di-lowercase. */
    public static List<String> extractMentions(String text) {
        Matcher matcher = MENTION.matcher(text.toLowerCase(Locale.ROOT));
        Set<String> seen = new LinkedHashSet<>();
        while (matcher.find()) {
            seen.add(matcher.group(1));
        }
        return new ArrayList<>(seen);
    }

    /** Case-sensitive pada teks asli, sama seperti Python. */
    public static boolean hasMentions(String text) {
        return MENTION.matcher(text).find();
    }

    /** {@code @kode} menjadi {@code **@kode**}, case-sensitive pada teks asli. */
    public static String highlightMentions(String text) {
        return MENTION.matcher(text).replaceAll(match -> Matcher.quoteReplacement("**@" + match.group(1) + "**"));
    }
}
