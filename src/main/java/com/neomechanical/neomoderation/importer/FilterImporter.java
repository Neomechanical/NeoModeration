package com.neomechanical.neomoderation.importer;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Reads the word lists of another chat filter from its folder under {@code plugins/}.
 * The name an admin types is matched against the folders that exist, so no typed
 * text ever becomes a path. Reading changes nothing.
 */
public final class FilterImporter {
    private static final List<FilterParser> PARSERS =
            List.of(new ChatControlParser(), new YamlListsParser(), new WordsFileParser());

    private final Path pluginsFolder;

    public FilterImporter(Path pluginsFolder) {
        this.pluginsFolder = pluginsFolder;
    }

    /** The plugin's own folder, matched ignoring case, or empty when no such folder exists. */
    public Optional<Path> folderFor(String name) throws IOException {
        if (name == null || name.isBlank() || !Files.isDirectory(pluginsFolder)) {
            return Optional.empty();
        }
        try (Stream<Path> stream = Files.list(pluginsFolder)) {
            return stream.filter(Files::isDirectory)
                    .filter(path -> path.getFileName().toString().equalsIgnoreCase(name.strip()))
                    .findFirst();
        }
    }

    /** Folder names an admin can import from, for tab completion. */
    public List<String> folderNames() {
        if (!Files.isDirectory(pluginsFolder)) {
            return List.of();
        }
        try (Stream<Path> stream = Files.list(pluginsFolder)) {
            return stream.filter(Files::isDirectory).map(path -> path.getFileName().toString())
                    .sorted(String.CASE_INSENSITIVE_ORDER).toList();
        } catch (IOException unreadable) {
            return List.of();
        }
    }

    /** Everything every format finds in {@code folder}. */
    public ImportedLists read(Path folder) throws IOException {
        ImportedLists all = new ImportedLists();
        for (FilterParser parser : PARSERS) {
            all.merge(parser.parse(folder));
        }
        return all;
    }

    /**
     * The exceptions that are not also banned words, ignoring case. An exception always wins, so one equal to a
     * banned word would let that word through: it is never brought in, whichever list named it.
     */
    public static List<String> notBanned(List<String> exceptions, List<String> banned) {
        return onlyNew(exceptions, banned);
    }

    /** The entries of {@code incoming} that {@code existing} does not already hold, ignoring case. */
    public static List<String> onlyNew(List<String> incoming, List<String> existing) {
        Set<String> known = existing.stream().map(word -> word.toLowerCase(Locale.ROOT)).collect(Collectors.toSet());
        List<String> fresh = new ArrayList<>();
        for (String word : incoming) {
            if (!known.contains(word.toLowerCase(Locale.ROOT))) {
                fresh.add(word);
            }
        }
        return fresh;
    }
}
