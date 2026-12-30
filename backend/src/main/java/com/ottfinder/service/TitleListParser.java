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
     * @param skipped   a heading or sentence, reported back but not searched for
     */
    public record ParsedLine(String input, String title, String fullTitle, Double rating, Integer year,
                             boolean skipped) {}

    private static final Pattern BULLET = Pattern.compile("^(?:[-*•‣▪]|\\d{1,3}[.)])\\s+");
    private static final Pattern YEAR = Pattern.compile("^(.+?)\\s*\\(((?:19|20)\\d{2})\\)$");

    // Clear separators: tab, two or more spaces, " - ", " | ", ":"
    private static final Pattern SEPARATED_RATING = Pattern.compile(
            "^(.+?)(?:\\s*\\t\\s*|\\s{2,}|\\s+[-–—|]\\s+|:\\s+)\\(?(\\d{1,2}(?:\\.\\d)?)(?:\\s*/\\s*10)?\\)?$");
    private static final Pattern BRACKETED_OR_OUT_OF_TEN = Pattern.compile(
            "^(.+?)\\s+(?:\\((\\d{1,2}(?:\\.\\d)?)(?:\\s*/\\s*10)?\\)|(\\d{1,2}(?:\\.\\d)?)\\s*/\\s*10)$");
    private static final Pattern SPACED_DECIMAL = Pattern.compile("^(.+?) (\\d\\.\\d)$");

    // "The Odyssey    Upcoming", "The Kashmir?    —": a note where the rating would be
    private static final Pattern NOTE = Pattern.compile(
            "^(.+?)(?:\\s*\\t\\s*|\\s{2,}|\\s+[-–—|]\\s+)(?:upcoming|tba|tbd|series|movie|n/?a|-|–|—"
                    + "|not yet established|not rated|short/independent|needs title verification)$",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern COUNTRY = Pattern.compile("^(.+?)\\s*\\((?:US|UK)\\)$");
    // "Movie    IMDb": the header row of a table
    private static final Pattern TABLE_HEADER = Pattern.compile(
            "^.+?(?:\\s*\\t\\s*|\\s{2,})(?:imdb|rating|ratings|score)$", Pattern.CASE_INSENSITIVE);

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

            boolean skipped = false;
            if (rating == null) {
                Matcher note = NOTE.matcher(title);
                if (note.matches()) {
                    title = note.group(1).strip();
                } else {
                    skipped = TABLE_HEADER.matcher(title).matches() || isSentence(title);
                }
            }

            Matcher country = COUNTRY.matcher(title);
            if (country.matches()) title = country.group(1).strip();

            Integer year = null;
            Matcher y = YEAR.matcher(title);
            if (y.matches()) {
                title = y.group(1).strip();
                year = Integer.valueOf(y.group(2));
            }
            lines.add(new ParsedLine(input, title, fullTitle, rating, year, skipped));
        }
        skipHeadings(lines);
        return lines;
    }

    private static boolean isSentence(String line) {
        int count = line.split("\\s+").length;
        return count > 9 || (count > 4 && line.endsWith("."));
    }

    /** Unrated lines directly above a table header are section headings. */
    private static void skipHeadings(List<ParsedLine> lines) {
        for (int i = 0; i < lines.size(); i++) {
            if (!TABLE_HEADER.matcher(lines.get(i).title()).matches()) continue;
            for (int j = i - 1; j >= 0 && lines.get(j).rating() == null; j--) {
                ParsedLine l = lines.get(j);
                if (NOTE.matcher(l.input()).matches()) break;  // a title with a note, not a heading
                lines.set(j, new ParsedLine(l.input(), l.title(), null, null, l.year(), true));
            }
        }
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
