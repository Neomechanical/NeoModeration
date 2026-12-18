package com.neomechanical.neomoderation.commands.subcommands;

import com.neomechanical.neomoderation.NeoModerationPlugin;
import com.neomechanical.neomoderation.Permissions;
import com.neomechanical.neomoderation.commands.RuleListEditor.RuleList;
import com.neomechanical.neomoderation.commands.SubCommand;
import com.neomechanical.neomoderation.importer.FilterImporter;
import com.neomechanical.neomoderation.importer.ImportFailure;
import com.neomechanical.neomoderation.importer.ImportedLists;
import com.neomechanical.neomoderation.importer.SafeExceptions;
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
    /** Exceptions on one line of the preview; every one that will be added is listed, over as many lines as it takes. */
    private static final int EXCEPTIONS_A_LINE = 40;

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
        if (!confirmed) {
            Plan plan = plan(plugin.getConfig(), found);
            if (plan.nothingFound()) {
                messages.send(sender, "import.none-found", Map.of("plugin", name));
                return;
            }
            messages.send(sender, "import.preview", counts(name, label, plan.banned().size(), plan.exceptions().add().size(),
                    plan.kept(), plan.skipped()));
            if (!plan.banned().isEmpty()) {
                messages.send(sender, "import.preview-words", Map.of("sample", sample(plan.banned(), PREVIEW_WORDS)));
            }
            // An exception always wins over a banned word, so every one that would be added is shown first.
            listExceptions(sender, plan.exceptions().add());
            sayLeftOut(sender, plan);
            if (plan.exceptions().waiting() > 0) {
                messages.send(sender, "import.preview-more", Map.of("count", String.valueOf(plan.exceptions().waiting()),
                        "label", label, "plugin", name));
            }
            return;
        }
        // The plan is made again under the config lock, from the lists as they stand: only what is still missing
        // is added, and an exception a word banned since the preview would flag is left out.
        Plan[] made = new Plan[1];
        plugin.editConfig(config -> {
            Plan plan = plan(config, found);
            made[0] = plan;
            boolean hadNoWords = config.getStringList(RuleList.BANNED_WORDS.path()).stream().allMatch(String::isBlank);
            List<String> packsBefore = packsInForce(config, false);
            add(config, RuleList.BANNED_WORDS.path(), plan.banned());
            if (hadNoWords && !plan.banned().isEmpty() && !packsBefore.equals(packsInForce(config, true))) {
                // An empty banned list means word filtering is off, and "auto" only picks a language pack
                // while it is not: pin the packs that were in force so the import switches nothing on.
                config.set(PACKS_PATH, packsBefore);
            }
            add(config, RuleList.ALLOWED_WORDS.path(), plan.exceptions().add());
            return !plan.addsNothing();
        });
        Plan plan = made[0];
        if (plan.nothingFound()) {
            messages.send(sender, "import.none-found", Map.of("plugin", name));
            return;
        }
        if (plan.addsNothing()) {
            messages.send(sender, "import.nothing-new", Map.of("plugin", name));
            sayLeftOut(sender, plan);
            return;
        }
        messages.send(sender, "import.done", counts(name, label, plan.banned().size(), plan.exceptions().add().size(),
                plan.kept(), plan.skipped()));
        // Said again once added, so an admin who confirmed without a dry run still sees each exception.
        listExceptions(sender, plan.exceptions().add());
    }

    /**
     * What one import would add to the lists as they stand: the banned words not here yet, and the exceptions not here
     * yet that the filter, with those words in it, would not flag itself.
     */
    private record Plan(List<String> banned, SafeExceptions.Pick exceptions, int kept, int skipped, boolean nothingFound) {
        boolean addsNothing() {
            return banned.isEmpty() && exceptions.add().isEmpty();
        }
    }

    private static Plan plan(org.bukkit.configuration.file.FileConfiguration config, ImportedLists found) {
        List<String> bannedHere = config.getStringList(RuleList.BANNED_WORDS.path());
        List<String> newBanned = FilterImporter.onlyNew(found.bannedWords(), bannedHere);
        List<String> candidates = FilterImporter.onlyNew(found.allowedWords(), config.getStringList(RuleList.ALLOWED_WORDS.path()));
        List<String> bannedAfter = new ArrayList<>(bannedHere);
        bannedAfter.addAll(newBanned);
        // Checked against the packs "auto" could pick as well as the ones in force: the wider filter leaves more out.
        SafeExceptions.Pick exceptions = SafeExceptions.pick(candidates, bannedAfter, packsInForce(config, true),
                config.getBoolean("moderation.offline.normalizeLeetspeak", true), config.getString("locale", "en_US"));
        return new Plan(newBanned, exceptions,
                found.bannedWords().size() - newBanned.size() + found.allowedWords().size() - candidates.size(),
                found.skipped() + exceptions.leftOut().size(),
                found.bannedWords().isEmpty() && found.allowedWords().isEmpty());
    }

    private void sayLeftOut(CommandSender sender, Plan plan) {
        if (!plan.exceptions().leftOut().isEmpty()) {
            plugin.messages().send(sender, "import.preview-left-out",
                    Map.of("sample", sample(plan.exceptions().leftOut(), PREVIEW_WORDS)));
        }
    }

    private void listExceptions(CommandSender sender, List<String> exceptions) {
        for (int from = 0; from < exceptions.size(); from += EXCEPTIONS_A_LINE) {
            plugin.messages().send(sender, "import.preview-exceptions", Map.of("sample",
                    String.join(", ", exceptions.subList(from, Math.min(from + EXCEPTIONS_A_LINE, exceptions.size())))));
        }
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

    private static void add(org.bukkit.configuration.file.FileConfiguration config, String path, List<String> fresh) {
        if (fresh.isEmpty()) {
            return;
        }
        List<String> values = new ArrayList<>(config.getStringList(path));
        values.addAll(fresh);
        config.set(path, values);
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
