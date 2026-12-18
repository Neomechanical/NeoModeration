package com.neomechanical.neomoderation.importer;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

/**
 * ChatControl's rule files ({@code rules/*.rs}): a {@code match} line holds a banned
 * word and an {@code ignore string} line one exception. A {@code match} that is a
 * pattern rather than a word is counted as skipped.
 */
final class ChatControlParser implements FilterParser {
    static final String RULES_FOLDER = "rules";

    @Override
    public ImportedLists parse(Path folder) throws IOException {
        ImportedLists lists = new ImportedLists();
        Path rules = folder.resolve(RULES_FOLDER);
        if (!Files.isDirectory(rules)) {
            return lists;
        }
        List<Path> files;
        try (Stream<Path> stream = Files.list(rules)) {
            files = stream.filter(path -> path.getFileName().toString().toLowerCase().endsWith(".rs"))
                    .sorted().toList();
        }
        for (Path file : files) {
            for (String line : FileReading.lines(file)) {
                String trimmed = line.strip();
                if (trimmed.startsWith("match ")) {
                    lists.addBanned(withoutFlags(trimmed.substring("match ".length())));
                } else if (trimmed.startsWith("ignore string ")) {
                    lists.addAllowed(trimmed.substring("ignore string ".length()));
                }
            }
        }
        return lists;
    }

    /** ChatControl patterns often open with a case flag or word boundaries around a plain word. */
    private static String withoutFlags(String pattern) {
        String text = pattern.strip();
        if (text.startsWith("(?i)")) {
            text = text.substring(4);
        }
        if (text.startsWith("\\b") && text.endsWith("\\b") && text.length() > 4) {
            text = text.substring(2, text.length() - 2);
        }
        return text;
    }
}
