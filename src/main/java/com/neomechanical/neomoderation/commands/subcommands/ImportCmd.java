package com.neomechanical.neomoderation.commands.subcommands;

import com.neomechanical.neomoderation.NeoModerationPlugin;
import com.neomechanical.neomoderation.Permissions;
import com.neomechanical.neomoderation.commands.RuleListEditor.RuleList;
import com.neomechanical.neomoderation.commands.SubCommand;
import com.neomechanical.neomoderation.importer.FilterImporter;
import com.neomechanical.neomoderation.importer.ImportFailure;
import com.neomechanical.neomoderation.importer.ImportedLists;
import com.neomechanical.neomoderation.config.OfflineModerationSettings;
import com.neomechanical.neomoderation.messages.MessageService;
import com.neomechanical.neomoderation.moderation.BundledWordPacks;
import org.bukkit.command.CommandSender;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * One-time import of another chat filter's banned words and exceptions. With no
 * {@code confirm} it only counts; with it, it adds the entries NeoModeration does not
 * hold yet. It never removes or rewrites an entry and never changes a mode or switch.
 */
public class ImportCmd implements SubCommand {
    private static final String PACKS_PATH = "moderation.offline.languagePacks";
    private static final int PREVIEW_WORDS = 10;
    private static final int PREVIEW_EXCEPTIONS = 30;

    private final NeoModerationPlugin plugin;

    public ImportCmd(NeoModerationPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public String getName() {
        return "import";
    }

    @Override
    public String getPermission() {
        return Permissions.IMPORT;
    }

    @Override
    public void execute(CommandSender sender, String label, String[] args) {
        MessageService messages = plugin.messages();
        if (args.length < 2 || args.length > 3 || (args.length == 3 && !"confirm".equalsIgnoreCase(args[2]))) {
            messages.send(sender, "import.usage", Map.of("label", label));
            return;
        }
        String name = args[1];
        boolean confirmed = args.length == 3;
        // Another plugin's folder can be large: it is read off the main thread, and the answer comes back on it.
        plugin.runAsync(() -> {
            Reading reading = read(name);
            plugin.runSync(() -> answer(sender, label, name, confirmed, reading));
        });
    }

    /** What reading the folder gave: the lists, or the line that says why not. */
    private record Reading(ImportedLists lists, String failureKey, Map<String, String> failureValues) {
        static Reading failed(String key, Map<String, String> values) {
            return new Reading(null, key, values);
        }
    }

    private Reading read(String name) {
        FilterImporter importer = importer();
        try {
            Optional<java.nio.file.Path> folder = importer.folderFor(name);
            if (folder.isEmpty()) {
                return Reading.failed("import.no-folder", Map.of("plugin", name));
            }
            return new Reading(importer.read(folder.get()), null, Map.of());
        } catch (ImportFailure failure) {
            return Reading.failed(failure.kind().messageKey(), Map.of("file", failure.file()));
        } catch (IOException | RuntimeException unreadable) {
            // Whatever went wrong reading another plugin's files, the admin gets an answer.
            return Reading.failed(ImportFailure.Kind.UNREADABLE.messageKey(), Map.of("file", name));
        }
    }

    private void answer(CommandSender sender, String label, String name, boolean confirmed, Reading reading) {
        MessageService messages = plugin.messages();
        if (reading.lists() == null) {
            messages.send(sender, reading.failureKey(), reading.failureValues());
            return;
        }
        ImportedLists found = reading.lists();
        List<String> banned = found.bannedWords();
        List<String> everyException = found.allowedWords();
        // Never an exception equal to a banned word, from this import or already set here.
        List<String> allowed = FilterImporter.notBanned(FilterImporter.notBanned(everyException, banned),
                plugin.getConfig().getStringList(RuleList.BANNED_WORDS.path()));
        int skipped = found.skipped() + everyException.size() - allowed.size();
        if (banned.isEmpty() && allowed.isEmpty()) {
            messages.send(sender, "import.none-found", Map.of("plugin", name));
            return;
        }
        List<String> newBanned = FilterImporter.onlyNew(banned, plugin.getConfig().getStringList(RuleList.BANNED_WORDS.path()));
        List<String> newAllowed = FilterImporter.onlyNew(allowed, plugin.getConfig().getStringList(RuleList.ALLOWED_WORDS.path()));
        if (!confirmed) {
            messages.send(sender, "import.preview", counts(name, label, newBanned.size(), newAllowed.size(),
                    banned.size() - newBanned.size() + allowed.size() - newAllowed.size(), skipped));
            // An exception always wins over a banned word, so every new one is shown before anything is added.
            if (!newBanned.isEmpty()) {
                messages.send(sender, "import.preview-words", Map.of("sample", sample(newBanned, PREVIEW_WORDS)));
            }
            if (!newAllowed.isEmpty()) {
                messages.send(sender, "import.preview-exceptions", Map.of("sample", sample(newAllowed, PREVIEW_EXCEPTIONS)));
            }
            return;
        }
        // The lists are read again under the config lock: only what is still missing is added.
        int[] added = new int[2];
        plugin.editConfig(config -> {
            boolean hadNoWords = config.getStringList(RuleList.BANNED_WORDS.path()).stream().allMatch(String::isBlank);
            List<String> packsBefore = packsInForce(config, false);
            added[0] = addMissing(config, RuleList.BANNED_WORDS.path(), banned);
            if (hadNoWords && added[0] > 0 && !packsBefore.equals(packsInForce(config, true))) {
                // An empty banned list means word filtering is off, and "auto" only picks a language pack
                // while it is not: pin the packs that were in force so the import switches nothing on.
                config.set(PACKS_PATH, packsBefore);
            }
            added[1] = addMissing(config, RuleList.ALLOWED_WORDS.path(),
                    FilterImporter.notBanned(allowed, config.getStringList(RuleList.BANNED_WORDS.path())));
            return added[0] + added[1] > 0;
        });
        if (added[0] + added[1] == 0) {
            messages.send(sender, "import.nothing-new", Map.of("plugin", name));
            return;
        }
        messages.send(sender, "import.done", counts(name, label, added[0], added[1],
                banned.size() - added[0] + allowed.size() - added[1], skipped));
    }

    /** The first {@code most} entries, then how many more there are: "a, b, c (+12)". */
    private static String sample(List<String> entries, int most) {
        String shown = String.join(", ", entries.subList(0, Math.min(most, entries.size())));
        return entries.size() > most ? shown + " (+" + (entries.size() - most) + ")" : shown;
    }

    private static List<String> packsInForce(org.bukkit.configuration.file.FileConfiguration config, boolean autoAllowed) {
        List<String> requested = config.get(PACKS_PATH) == null
                ? OfflineModerationSettings.DEFAULT_LANGUAGE_PACKS : config.getStringList(PACKS_PATH);
        return BundledWordPacks.select(requested, config.getString("locale", "en_US"), autoAllowed);
    }

    private static Map<String, String> counts(String name, String label, int banned, int allowed, int kept, int skipped) {
        return Map.of("plugin", name, "label", label, "banned", String.valueOf(banned),
                "allowed", String.valueOf(allowed), "kept", String.valueOf(kept), "skipped", String.valueOf(skipped));
    }

    private static int addMissing(org.bukkit.configuration.file.FileConfiguration config, String path, List<String> incoming) {
        List<String> values = new ArrayList<>(config.getStringList(path));
        List<String> fresh = FilterImporter.onlyNew(incoming, values);
        if (fresh.isEmpty()) {
            return 0;
        }
        values.addAll(fresh);
        config.set(path, values);
        return fresh.size();
    }

    private FilterImporter importer() {
        File data = plugin.getDataFolder();
        File plugins = data == null ? null : data.getAbsoluteFile().getParentFile();
        return new FilterImporter(plugins == null ? new File("plugins").toPath() : plugins.toPath());
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, String[] args) {
        if (args.length == 2) {
            return importer().folderNames().stream()
                    .filter(name -> name.toLowerCase(Locale.ROOT).startsWith(args[1].toLowerCase(Locale.ROOT)))
                    .toList();
        }
        if (args.length == 3) {
            return SubCommand.filterPrefix(args[2], "confirm");
        }
        return List.of();
    }
}
