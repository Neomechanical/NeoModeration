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
 * at the top of a file or under a section that names words or a filter: plugins use those names for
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
    /** A section whose name holds one of these is about words, so a bare list name under it is a word list. */
    private static final List<String> WORD_SECTIONS = List.of("word", "swear", "profan", "curse", "censor", "filter");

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
            } catch (InvalidConfigurationException | ImportFailure unusable) {
                // A YAML file that is too big, unreadable or broken is left out and counted; it may be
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

    /** {@code underWords}: this section, or one above it, has a name that is about words or a filter. */
    private static void walk(ConfigurationSection section, ImportedLists lists, boolean underWords) {
        boolean bareNamesAreWords = underWords || section.getParent() == null;
        for (String key : section.getKeys(false)) {
            String normal = key.toLowerCase(Locale.ROOT).replaceAll("[-_ ]", "");
            if (section.isList(key)) {
                boolean banned = BANNED_KEYS.contains(normal) || bareNamesAreWords && BARE_BANNED_KEYS.contains(normal);
                if (banned || ALLOWED_KEYS.contains(normal) || bareNamesAreWords && BARE_ALLOWED_KEYS.contains(normal)) {
                    for (Object item : section.getList(key)) {
                        if (item == null) {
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
                walk(section.getConfigurationSection(key), lists,
                        underWords || WORD_SECTIONS.stream().anyMatch(normal::contains));
            }
        }
    }
}
