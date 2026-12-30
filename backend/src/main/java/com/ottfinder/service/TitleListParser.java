package com.ottfinder.service;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Reads lines such as "Kaala Paani    7.4" and decides when two titles are the same. */
public final class TitleListParser {

    /**
     * @param fullTitle set only when the rating was separated by a single space, so the number
     *                  might really be part of the title (for example "Robot 2.0")
     */
    public record ParsedLine(String input, String title, String fullTitle, Double rating, Integer year) {}

    private static final Pattern BULLET = Pattern.compile("^(?:[-*•‣▪]|\\d{1,3}[.)])\\s+");
    private static final Pattern YEAR = Pattern.compile("^(.+?)\\s*\\(((?:19|20)\\d{2})\\)$");

    // Clear separators: tab, two or more spaces, " - ", " | ", ":"
    private static final Pattern SEPARATED_RATING = Pattern.compile(
            "^(.+?)(?:\\s*\\t\\s*|\\s{2,}|\\s+[-–—|]\\s+|:\\s+)\\(?(\\d{1,2}(?:\\.\\d)?)(?:\\s*/\\s*10)?\\)?$");
    private static final Pattern BRACKETED_OR_OUT_OF_TEN = Pattern.compile(
            "^(.+?)\\s+(?:\\((\\d{1,2}(?:\\.\\d)?)(?:\\s*/\\s*10)?\\)|(\\d{1,2}(?:\\.\\d)?)\\s*/\\s*10)$");
    private static final Pattern SPACED_DECIMAL = Pattern.compile("^(.+?) (\\d\\.\\d)$");

    private TitleListParser() {}

    public static List<ParsedLine> parse(String text) {
        List<ParsedLine> lines = new ArrayList<>();
        for (String raw : text.split("\\R")) {
            String input = raw.replace('\u00a0', ' ').strip();
            String line = BULLET.matcher(input).replaceFirst("").strip();
            if (line.isEmpty()) continue;

            String title = line;
            String fullTitle = null;
            Double rating = null;

            Matcher m = SEPARATED_RATING.matcher(line);
            if (!m.matches()) m = BRACKETED_OR_OUT_OF_TEN.matcher(line);
            if (!m.matches()) {
                m = SPACED_DECIMAL.matcher(line);
                if (m.matches()) fullTitle = line;
            }
            if (m.matches()) {
                String number = m.group(2) != null ? m.group(2) : m.group(3);
                double value = Double.parseDouble(number);
                if (value <= 10) {
                    title = m.group(1).strip();
                    rating = value;
                } else {
                    fullTitle = null;
                }
            }

            Integer year = null;
            Matcher y = YEAR.matcher(title);
            if (y.matches()) {
                title = y.group(1).strip();
                year = Integer.valueOf(y.group(2));
            }
            lines.add(new ParsedLine(input, title, fullTitle, rating, year));
        }
        return lines;
    }

    /** Words of a title with case, accents and punctuation removed, separated by single spaces. */
    public static String words(String title) {
        if (title == null) return "";
        String s = Normalizer.normalize(title, Normalizer.Form.NFD)
                .replaceAll("[\\u0300-\\u036f]", "")  // Latin accents only; Indic vowel signs are kept
                .toLowerCase(java.util.Locale.ROOT)
                .replace("&", " and ")
                .replaceAll("['’]", "");
        return Normalizer.normalize(s, Normalizer.Form.NFC)
                .replaceAll("[^\\p{L}\\p{M}\\p{N}]+", " ")
                .strip();
    }

    /** Key for exact matching: capitals, spacing and punctuation do not count. */
    public static String key(String title) {
        return words(title).replace(" ", "");
    }
}
