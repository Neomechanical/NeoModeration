package com.neomechanical.neomoderation.importer;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * What one other filter's files held: banned words and exceptions, in file order and
 * without repeats, plus how many entries were left out (patterns that are not plain
 * words, entries too long, or past the cap).
 */
public final class ImportedLists {
    /** Most entries taken into one list in one import. */
    public static final int MAX_PER_LIST = 5000;

    private final Map<String, String> banned = new LinkedHashMap<>();
    private final Map<String, String> allowed = new LinkedHashMap<>();
    private int skipped;

    public List<String> bannedWords() {
        return new ArrayList<>(banned.values());
    }

    public List<String> allowedWords() {
        return new ArrayList<>(allowed.values());
    }

    public int skipped() {
        return skipped;
    }

    void addBanned(String word) {
        add(banned, word);
    }

    void addAllowed(String word) {
        add(allowed, word);
    }

    void skip() {
        skipped++;
    }

    void merge(ImportedLists other) {
        other.banned.values().forEach(this::addBanned);
        other.allowed.values().forEach(this::addAllowed);
        skipped += other.skipped;
    }

    private void add(Map<String, String> into, String raw) {
        String word = EntryCleaner.clean(raw);
        if (word == null) {
            if (raw != null && !raw.isBlank() && !raw.strip().startsWith("#")) {
                skipped++;
            }
            return;
        }
        String key = word.toLowerCase(Locale.ROOT);
        if (into.containsKey(key)) {
            return;
        }
        if (into.size() >= MAX_PER_LIST) {
            skipped++;
            return;
        }
        into.put(key, word);
    }
}
