package com.neomechanical.neomoderation.importer;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Stream;

/**
 * YAML configs of the common word filters, in the folder's top-level .yml and .yaml files. A list under a
 * key that names words ({@code banned-words}, {@code swear-words}, {@code allowed-words}...) is taken at any
 * depth. A bare {@code blacklist}, {@code whitelist}, {@code exceptions} or {@code exemptions} is taken only
 * at the top of a file or right under a section that names words or a chat filter: plugins use those names for
 * commands, players and channels too, and such a list taken as exceptions would let banned words through.
 * A folder with a {@code rules/} folder keeps its words there ({@link ChatControlParser}), so its YAML is
 * settings and is not read for lists at all.
 */
final class YamlListsParser implements FilterParser {
    private static final Set<String> BANNED_KEYS = Set.of("bannedwords", "blockedwords", "badwords",
            "blacklistedwords", "swearwords", "swears", "censoredwords", "filteredwords", "bannedphrases");
    private static final Set<String> ALLOWED_KEYS = Set.of("whitelistedwords", "allowedwords",
            "ignoredwords", "safewords", "allowedphrases");
    private static final Set<String> BARE_BANNED_KEYS = Set.of("blacklist");
    private static final Set<String> BARE_ALLOWED_KEYS = Set.of("whitelist", "exceptions", "exemptions");
    /** A section whose name holds one of these is about words, so a bare list name right under it is a word list. */
    private static final List<String> WORD_SECTIONS = List.of("word", "swear", "profan", "curse", "censor");
    /** "word" inside these is not about words. */
    private static final List<String> NOT_WORD_SECTIONS = List.of("password", "passphrase", "keyword");
    /** A filter section counts only by these names: "command-filter" or "world-filter" hold other lists. */
    private static final Set<String> FILTER_SECTIONS = Set.of("filter", "filters", "chatfilter", "messagefilter", "textfilter");

    @Override
    public ImportedLists parse(Path folder) throws IOException {
        ImportedLists lists = new ImportedLists();
        if (Files.isDirectory(folder.resolve(ChatControlParser.RULES_FOLDER))) {
            return lists;
        }
        List<Path> files;
        try (Stream<Path> stream = Files.list(folder)) {
            files = stream.filter(Files::isRegularFile).filter(YamlListsParser::isYaml).sorted().toList();
        }
        for (Path file : files) {
            YamlConfiguration yaml = new YamlConfiguration();
            try {
                yaml.loadFromString(FileReading.text(file));
            } catch (InvalidConfigurationException | ImportFailure | StackOverflowError unusable) {
                // A YAML file that is too big, unreadable, broken or nested in itself is left out and counted; it may be
                // unrelated data (a player-data file), so it must not stop the lists found elsewhere.
                lists.skip();
                continue;
            }
            walk(yaml, lists, false);
        }
        return lists;
    }

    private static boolean isYaml(Path file) {
        String name = file.getFileName().toString().toLowerCase(Locale.ROOT);
        return name.endsWith(".yml") || name.endsWith(".yaml");
    }

    /** {@code aboutWords}: this section's own name is about words or a chat filter; it is not handed down. */
    private static void walk(ConfigurationSection section, ImportedLists lists, boolean aboutWords) {
        boolean bareNamesAreWords = aboutWords || section.getParent() == null;
        for (String key : section.getKeys(false)) {
            String normal = key.toLowerCase(Locale.ROOT).replaceAll("[-_ ]", "");
            if (section.isList(key)) {
                boolean banned = BANNED_KEYS.contains(normal) || bareNamesAreWords && BARE_BANNED_KEYS.contains(normal);
                if (banned || ALLOWED_KEYS.contains(normal) || bareNamesAreWords && BARE_ALLOWED_KEYS.contains(normal)) {
                    for (Object item : section.getList(key)) {
                        if (!(item instanceof String || item instanceof Number || item instanceof Boolean)) {
                            // Words are plain values. A list in a list, which an alias can also point at itself, is none.
                            continue;
                        }
                        if (banned) {
                            lists.addBanned(item.toString());
                        } else {
                            lists.addAllowed(item.toString());
                        }
                    }
                }
            } else if (section.isConfigurationSection(key)) {
                walk(section.getConfigurationSection(key), lists, FILTER_SECTIONS.contains(normal)
                        || WORD_SECTIONS.stream().anyMatch(normal::contains)
                        && NOT_WORD_SECTIONS.stream().noneMatch(normal::contains));
            }
        }
    }
}
