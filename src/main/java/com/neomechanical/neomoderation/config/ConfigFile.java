package com.neomechanical.neomoderation.config;

import org.bukkit.configuration.Configuration;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A YAML file of the server's own, and what to do when a typo makes it unreadable. Bukkit reads such a file as an
 * empty one, so saving after that would cost the server its key, words and actions.
 */
public final class ConfigFile {
    private static final Pattern PARSER_POSITION = Pattern.compile("line \\d+, column \\d+");
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd-HHmmss");

    private ConfigFile() {
    }

    /** Why {@code file} cannot be read, such as "line 4, column 5", or null when it can be or is not there. */
    public static String fault(File file) {
        if (!file.exists()) {
            return null;
        }
        try {
            new YamlConfiguration().load(file);
            return null;
        } catch (IOException | InvalidConfigurationException e) {
            String position = position(e);
            return position == null ? firstLine(e) : position;
        }
    }

    /** Copies an unreadable {@code file} beside itself, as the server wrote it; null when it can be read. */
    public static File keepUnreadable(File file) throws IOException {
        if (fault(file) == null) {
            return null;
        }
        String name = file.getName().replaceFirst("\\.yml$", "");
        File kept = new File(file.getParentFile(), name + "-unreadable-" + LocalDateTime.now().format(STAMP) + ".yml");
        if (!kept.exists()) {
            Files.copy(file.toPath(), kept.toPath());
        }
        return kept;
    }

    /** Writes every shipped setting into an empty {@code config}: a setting that is missing counts as off. */
    public static void fillFromDefaults(Configuration config) {
        Configuration shipped = config.getDefaults();
        if (shipped == null) {
            return;
        }
        for (String path : shipped.getKeys(true)) {
            if (!shipped.isConfigurationSection(path)) {
                config.set(path, shipped.get(path));
            }
        }
    }

    /** Where the parser gave up last ("line 4, column 5"), or null when it does not say. */
    public static String position(Exception fault) {
        String position = null;
        Matcher where = PARSER_POSITION.matcher(String.valueOf(fault.getMessage()));
        while (where.find()) {
            position = where.group();
        }
        return position;
    }

    public static String firstLine(Exception fault) {
        String reason = fault.getMessage() == null ? fault.getClass().getSimpleName() : fault.getMessage().strip();
        int lineBreak = reason.indexOf('\n');
        return lineBreak > 0 ? reason.substring(0, lineBreak) : reason;
    }
}
