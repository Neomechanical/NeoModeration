package com.neomechanical.neomoderation.moderation;

import java.util.List;

/**
 * Where a banned word compiled by {@link OfflineRuleCompiler} matches in a
 * normalised message: from a token's start to a token's end, across the
 * separators between, never inside an allowed phrase, and never where the
 * match reads as everyday words ({@link EverydayWords}).
 */
final class RuleMatcher {

    private RuleMatcher() {
    }

    /**
     * The first match of {@code word} at or after {@code from} that is not
     * everyday words of one language (see {@link EverydayWords}), nor a word and
     * the number after it ("pak 1 diamant"), or {@code null}. A word written with
     * a space is read across every space.
     */
    static int[] findWord(
            TextNormalizer.Normalized text,
            OfflineRuleCompiler.CompiledWord word,
            boolean[] masked,
            EverydayWords everyday,
            int from
    ) {
        int[] match;
        while ((match = findMatch(text, word, masked, from)) != null) {
            // A word written with a space is read across every space, unless a French elision inside
            // the match shows French words: "j'ai pas pu, t'es où ?" is no "pu tes". It never reads
            // its last digit as a number after its own pieces ("pu te 5"), and one the server wrote
            // with a space never reads a digit between English words as a number either: the owner's
            // "ass hole" catches "as 5 hole", while a pack's "pu tain" leaves "put 4 in" alone.
            boolean readAsWords = !word.spaced() && everyday.endsInCount(match[0], match[1])
                    || !(word.spaced() && word.ownList()) && everyday.aroundCount(match[0], match[1])
                    || (!word.spaced() || everyday.throughElision(match[0], match[1]))
                    && everyday.innocent(match[0], match[1], !word.ownList());
            if (!readAsWords) {
                return match;
            }
            from = match[0] + 1;
        }
        return null;
    }

    /**
     * Finds the first match of {@code word} at or after normalised index
     * {@code from}, or {@code null}. A match must start where a token starts and
     * finish where one finishes; between those points separators are ignored,
     * apostrophes included ("f'uck"), but a match never starts at an English
     * contraction's ending ("let's hit" is not "s hit") or at a digit read as the
     * last letter of the piece before it ("lvl 5 hit").
     */
    static int[] findMatch(
            TextNormalizer.Normalized text,
            OfflineRuleCompiler.CompiledWord word,
            boolean[] masked,
            int from
    ) {
        char[] chars = text.chars();
        boolean[] tokenStart = text.tokenStart();
        boolean[] tokenEnd = text.tokenEnd();
        boolean[] joinBlocked = text.joinBlocked();
        char[] runChars = word.runChars();
        int[] runLengths = word.runLengths();
        int length = chars.length;

        for (int start = from; start < length; start++) {
            if (!tokenStart[start] || masked[start] || joinBlocked[start] || text.noStart()[start]) {
                continue;
            }
            int position = start;
            int firstRunEnd = start + 1;
            boolean matched = true;
            for (int run = 0; run < runChars.length; run++) {
                if (position >= length || chars[position] != runChars[run]) {
                    matched = false;
                    break;
                }
                int runLength = 0;
                while (position + runLength < length && chars[position + runLength] == runChars[run]) {
                    if (masked[position + runLength]) {
                        break;
                    }
                    // The last letter ends the match at the first word end it can:
                    // "put a 4" is "put a" and a number, and "fuck kids" ends at "fuck".
                    if (run == runChars.length - 1
                            && runLength >= runLengths[run]
                            && tokenEnd[position + runLength - 1]) {
                        break;
                    }
                    runLength++;
                }
                if (run == 0) {
                    firstRunEnd = position + runLength;
                }
                if (runLength < runLengths[run]) {
                    matched = false;
                    break;
                }
                position += runLength;
            }
            if (matched && position > start && tokenEnd[position - 1]) {
                return new int[]{start, position};
            }
            start = Math.max(start, firstRunEnd - 1);
        }
        return null;
    }

    /**
     * Marks the characters of every allowed phrase so no banned word can match
     * inside one. Phrases match whole tokens in sequence.
     */
    static boolean[] maskAllowedPhrases(MessageTokens tokens, List<String[]> phrases) {
        TextNormalizer.Normalized text = tokens.text();
        boolean[] masked = new boolean[text.length()];
        for (String[] phrase : phrases) {
            if (!mayHold(text, phrase)) {
                continue;  // before the message is read into tokens: most chat holds no allowed phrase at all
            }
            for (int t = 0; t + phrase.length <= tokens.size(); t++) {
                boolean allMatch = true;
                for (int p = 0; p < phrase.length; p++) {
                    if (!tokens.get(t + p).letters().equals(phrase[p])) {
                        allMatch = false;
                        break;
                    }
                }
                if (allMatch) {
                    int begin = tokens.get(t).start();
                    int end = tokens.get(t + phrase.length - 1).end();
                    for (int i = begin; i < end; i++) {
                        masked[i] = true;
                    }
                }
            }
        }
        return masked;
    }

    /**
     * False when {@code phrase} cannot be in the text at all: a token's letters are consecutive characters of the
     * text, so every word of a phrase that matches is somewhere in it. The cheap test before the tokens are read.
     */
    private static boolean mayHold(TextNormalizer.Normalized text, String[] phrase) {
        for (String word : phrase) {
            if (!holds(text.chars(), word)) {
                return false;
            }
        }
        return true;
    }

    private static boolean holds(char[] chars, String word) {
        int length = word.length();
        char first = word.charAt(0);
        for (int start = 0; start + length <= chars.length; start++) {
            if (chars[start] != first) {
                continue;
            }
            int matched = 1;
            while (matched < length && chars[start + matched] == word.charAt(matched)) {
                matched++;
            }
            if (matched == length) {
                return true;
            }
        }
        return false;
    }
}
