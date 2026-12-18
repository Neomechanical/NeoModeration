package com.neomechanical.neomoderation.importer;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

/**
 * Plain word files: one word per line in the folder's top-level .txt files, "#" lines
 * ignored. A file whose name says whitelist, allowed, exception, ignore, safe or good holds
 * exceptions; one named like banned, bad, black, swear, curse, block or censor, or just
 * {@code words.txt} or {@code wordlist.txt}, holds banned words; any other file is left alone
 * ({@code keywords.txt} is not a banned list).
 */
final class WordsFileParser implements FilterParser {
    private static final List<String> ALLOWED_NAMES = List.of("white", "allow", "exception", "exempt", "ignore", "safe", "good");
    private static final List<String> BANNED_NAMES = List.of("ban", "bad", "black", "swear", "curse", "block", "censor");
    private static final List<String> BANNED_WHOLE_NAMES = List.of("words.txt", "wordlist.txt", "word-list.txt", "word_list.txt");

    @Override
    public ImportedLists parse(Path folder) throws IOException {
        ImportedLists lists = new ImportedLists();
        List<Path> files;
        try (Stream<Path> stream = Files.list(folder)) {
            files = stream.filter(Files::isRegularFile)
                    .filter(path -> path.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".txt"))
                    .sorted().toList();
        }
        for (Path file : files) {
            String name = file.getFileName().toString().toLowerCase(Locale.ROOT);
            boolean allowed = ALLOWED_NAMES.stream().anyMatch(name::contains);
            boolean banned = !allowed
                    && (BANNED_NAMES.stream().anyMatch(name::contains) || BANNED_WHOLE_NAMES.contains(name));
            if (!allowed && !banned) {
                continue;
            }
            for (String line : FileReading.lines(file)) {
                if (allowed) {
                    lists.addAllowed(line);
                } else {
                    lists.addBanned(line);
                }
            }
        }
        return lists;
    }
}
