package com.neomechanical.neomoderation.importer;

import com.neomechanical.neomoderation.config.OfflineModerationSettings;
import com.neomechanical.neomoderation.moderation.BundledWordPacks;
import com.neomechanical.neomoderation.moderation.OfflineModerationEngine;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Which imported exceptions may be added. An exception always wins over a banned word, so one the word filter
 * would itself flag ("heck.", a spaced or look-alike spelling, a phrase holding a banned word, a word of a
 * bundled language pack) would let that word through: it is left out, whichever list named it, and an admin who
 * means it adds it by hand. So is one that is flagged once its spaces and apostrophes are joiners ("who're",
 * "pen is"): typed plainly it is innocent, but as an exception it would excuse the same letters split on purpose.
 * The rest are taken a batch at a time, so every one that is added can be shown first.
 */
public final class SafeExceptions {
    /** The most exceptions one import adds: every one is listed in the preview. */
    public static final int BATCH = 200;
    /** The most candidates one import examines, so a huge list cannot stall the server thread. */
    private static final int MOST_EXAMINED = 5_000;

    /** The breaks an everyday phrase is typed with, which an exception matches whatever stands in them. */
    private static final Pattern JOINERS = Pattern.compile("[\\s'\u2019]+");

    private SafeExceptions() {
    }

    private static boolean flagged(String text, OfflineModerationSettings filter) {
        return OfflineModerationEngine.evaluate(text, filter).flagged();
    }

    /**
     * @param add     the exceptions to add, at most {@link #BATCH}
     * @param leftOut the examined ones the filter would flag
     * @param waiting how many candidates were not reached: the next import takes them up
     */
    public record Pick(List<String> add, List<String> leftOut, int waiting) {
    }

    /**
     * @param candidates  the exceptions not here yet, in the order they were found
     * @param bannedWords every banned word in force once the import is done: configured and imported
     * @param packs       the bundled language packs to check against
     */
    public static Pick pick(List<String> candidates, List<String> bannedWords, List<String> packs,
                            boolean normalizeLeetspeak, String locale) {
        // The filter as it will stand, with no exception of the server's own: an imported one must not ride on those.
        OfflineModerationSettings filter = new OfflineModerationSettings(true, false, normalizeLeetspeak,
                bannedWords.stream().map(String::trim).filter(word -> !word.isEmpty()).distinct().toList(),
                List.of(), List.of(), List.of(), packs, BundledWordPacks.wordsOf(packs), false, locale, false);
        List<String> add = new ArrayList<>();
        List<String> leftOut = new ArrayList<>();
        int examined = 0;
        for (String candidate : candidates) {
            if (add.size() == BATCH || examined == MOST_EXAMINED) {
                break;
            }
            examined++;
            (flagged(candidate, filter) || flagged(JOINERS.matcher(candidate).replaceAll("-"), filter) ? leftOut : add)
                    .add(candidate);
        }
        return new Pick(List.copyOf(add), List.copyOf(leftOut), candidates.size() - examined);
    }
}
