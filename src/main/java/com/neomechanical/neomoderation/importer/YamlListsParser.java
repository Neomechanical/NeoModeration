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
 * YAML configs of the common word filters: any list under a key named like a banned
 * list ({@code blacklist}, {@code banned-words}, {@code swear-words}...) or an
 * exceptions list ({@code whitelist}, {@code allowed-words}, {@code exceptions}...),
 * at any depth in the folder's top-level .yml and .yaml files.
 */
final class YamlListsParser implements FilterParser {
    private static final Set<String> BANNED_KEYS = Set.of("bannedwords", "blockedwords", "badwords", "blacklist",
            "blacklistedwords", "swearwords", "swears", "censoredwords", "filteredwords", "bannedphrases");
    private static final Set<String> ALLOWED_KEYS = Set.of("whitelist", "whitelistedwords", "allowedwords",
            "exceptions", "exemptions", "ignoredwords", "safewords", "allowedphrases");

    @Override
    public ImportedLists parse(Path folder) throws IOException {
        ImportedLists lists = new ImportedLists();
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
            walk(yaml, lists);
        }
        return lists;
    }

    private static boolean isYaml(Path file) {
        String name = file.getFileName().toString().toLowerCase(Locale.ROOT);
        return name.endsWith(".yml") || name.endsWith(".yaml");
    }

    private static void walk(ConfigurationSection section, ImportedLists lists) {
        for (String key : section.getKeys(false)) {
            String normal = key.toLowerCase(Locale.ROOT).replaceAll("[-_ ]", "");
            if (section.isList(key)) {
                boolean banned = BANNED_KEYS.contains(normal);
                if (banned || ALLOWED_KEYS.contains(normal)) {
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
                walk(section.getConfigurationSection(key), lists);
            }
        }
    }
}
