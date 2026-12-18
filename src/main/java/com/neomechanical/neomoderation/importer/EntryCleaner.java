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
     * an entry with fewer than two letters or digits, or one too long for a rule. One letter is never a word
     * here: as an exception it reads as that letter anywhere, and a banned word spelled with spaces would pass.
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
        if (word.codePoints().filter(Character::isLetterOrDigit).limit(2).count() < 2) {
            return null;
        }
        for (int i = 0; i < word.length(); i++) {
            if (PATTERN_CHARACTERS.indexOf(word.charAt(i)) >= 0) {
                return null;
            }
        }
        return InputLimits.isRuleValueLengthValid(word) ? word : null;
    }
}
