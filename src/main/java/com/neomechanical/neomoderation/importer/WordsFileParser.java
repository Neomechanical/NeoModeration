package com.neomechanical.neomoderation.importer;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

/**
 * Plain word files: one word per line in the folder's top-level .txt files, "#" lines
 * ignored. A file whose name says whitelist, allowed, exception or ignore holds
 * exceptions; one named like banned, bad, black, swear, block, censor or words holds
 * banned words; any other file is left alone.
 */
final class WordsFileParser implements FilterParser {
    private static final List<String> ALLOWED_NAMES = List.of("white", "allow", "exception", "exempt", "ignore", "safe");
    private static final List<String> BANNED_NAMES = List.of("ban", "bad", "black", "swear", "block", "censor", "word");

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
            boolean banned = !allowed && BANNED_NAMES.stream().anyMatch(name::contains);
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
