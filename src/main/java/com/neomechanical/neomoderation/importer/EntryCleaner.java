package com.neomechanical.neomoderation.importer;

import com.neomechanical.neomoderation.config.InputLimits;

/** Turns one line or list item from another filter into a plain word, or nothing. */
final class EntryCleaner {
    /** Characters that make an entry a pattern rather than a word: it would not mean the same here. */
    private static final String PATTERN_CHARACTERS = "\\^$|()[]{}?*+<>";

    private EntryCleaner() {
    }

    /**
     * The trimmed word, or null for a blank, a comment, a pattern, a command or marker ("/l", "@blacklist"),
     * an entry with a line break or a colour code in it, one too long for a rule, or one where any run of
     * letters or digits is a single character ("l", "s l", "s-l", "don't"). A single letter is never a word
     * here: as an exception it reads as that letter, and a banned word spelled with spaces would pass.
     */
    static String clean(String raw) {
        if (raw == null) {
            return null;
        }
        String word = raw.strip();
        if (word.length() >= 2 && (word.startsWith("\"") && word.endsWith("\"")
                || word.startsWith("'") && word.endsWith("'"))) {
            word = word.substring(1, word.length() - 1).strip();
        }
        if (word.isEmpty() || word.startsWith("#") || word.startsWith("/") || word.startsWith("@")) {
            return null;
        }
        if (word.codePoints().anyMatch(c -> Character.isISOControl(c) || c == '\u00a7' || changesDirection(c))
                || !everyRunIsAWord(word)) {
            return null;
        }
        for (int i = 0; i < word.length(); i++) {
            if (PATTERN_CHARACTERS.indexOf(word.charAt(i)) >= 0) {
                return null;
            }
        }
        return InputLimits.isRuleValueLengthValid(word) ? word : null;
    }

    /**
     * At least one run of letters or digits, and none of a single character. An accent or vowel sign belongs to the
     * letter before it: it neither ends the run nor adds to its length.
     */
    private static boolean everyRunIsAWord(String word) {
        int runs = 0;
        int length = 0;
        for (int i = 0; i <= word.length(); ) {
            int c = i < word.length() ? word.codePointAt(i) : ' ';
            if (Character.isLetterOrDigit(c)) {
                length++;
            } else if (length == 0 || !isMark(c)) {
                if (length == 1) {
                    return false;
                }
                runs += length > 0 ? 1 : 0;
                length = 0;
            }
            i += i < word.length() ? Character.charCount(c) : 1;
        }
        return runs > 0;
    }

    /** A character that turns the text around it: it would garble the line an entry is shown in. */
    private static boolean changesDirection(int c) {
        return c == 0x200E || c == 0x200F || (c >= 0x202A && c <= 0x202E) || (c >= 0x2066 && c <= 0x2069);
    }

    private static boolean isMark(int c) {
        int type = Character.getType(c);
        return type == Character.NON_SPACING_MARK || type == Character.COMBINING_SPACING_MARK;
    }
}
