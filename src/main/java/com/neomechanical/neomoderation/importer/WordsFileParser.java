package com.neomechanical.neomoderation.importer;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Plain word files: one word per line in the folder's top-level .txt files, "#" lines ignored. What a file
 * holds is read from its name with "-", "_", "." and spaces taken out. A banned name is looked for first, so
 * {@code disallowed-words.txt} and {@code unsafe-words.txt} are banned lists, never exceptions: an exception
 * equal to a banned word would let that word through. A name that says "not" before an allowed name
 * ({@code never-allowed.txt}, {@code not-safe-words.txt}) is a banned list too. Any other file is left alone
 * ({@code banner.txt}, {@code keywords.txt}).
 */
final class WordsFileParser implements FilterParser {
    private static final List<String> BANNED_PARTS = List.of("disallow", "notallow", "unallow", "unsafe", "banned",
            "badword", "blacklist", "blocklist", "blocked", "swear", "curse", "censor", "profan", "forbid", "prohibit");
    private static final Set<String> BANNED_NAMES = Set.of("words", "wordlist", "ban", "bans", "bad", "block");
    private static final List<String> ALLOWED_PARTS = List.of("whitelist", "allowlist", "allowed", "exception",
            "exempt", "ignore", "safeword", "goodword");
    private static final Set<String> ALLOWED_NAMES = Set.of("allow", "safe", "good", "white");
    /** "Not allowed", however it is spelled. */
    private static final Pattern NEGATED_ALLOWED = Pattern.compile("(un|non|not|never|dis)(allow|safe|good|permit|white)");

    /** True for a banned list, false for exceptions, null for a file that is neither. */
    static Boolean holdsBanned(String fileName) {
        String name = fileName.toLowerCase(Locale.ROOT).replaceFirst("\\.txt$", "").replaceAll("[-_. ]", "");
        if (BANNED_PARTS.stream().anyMatch(name::contains) || BANNED_NAMES.contains(name)
                || NEGATED_ALLOWED.matcher(name).find()) {
            return true;
        }
        if (ALLOWED_PARTS.stream().anyMatch(name::contains) || ALLOWED_NAMES.contains(name)) {
            return false;
        }
        return null;
    }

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
            Boolean banned = holdsBanned(file.getFileName().toString());
            if (banned == null) {
                continue;
            }
            boolean allowed = !banned;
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
