package com.neomechanical.neomoderation.commands.subcommands;

import com.neomechanical.neomoderation.NeoModerationPlugin;
import com.neomechanical.neomoderation.Permissions;
import com.neomechanical.neomoderation.commands.RuleListEditor.RuleList;
import com.neomechanical.neomoderation.commands.SubCommand;
import com.neomechanical.neomoderation.importer.FilterImporter;
import com.neomechanical.neomoderation.importer.ImportedLists;
import com.neomechanical.neomoderation.messages.MessageService;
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
        FilterImporter importer = importer();
        ImportedLists found;
        try {
            Optional<java.nio.file.Path> folder = importer.folderFor(name);
            if (folder.isEmpty()) {
                messages.send(sender, "import.no-folder", Map.of("plugin", name));
                return;
            }
            found = importer.read(folder.get());
        } catch (IOException unreadable) {
            messages.send(sender, "import.unreadable", Map.of("plugin", name, "reason", String.valueOf(unreadable.getMessage())));
            return;
        }
        List<String> banned = found.bannedWords();
        List<String> allowed = found.allowedWords();
        if (banned.isEmpty() && allowed.isEmpty()) {
            messages.send(sender, "import.none-found", Map.of("plugin", name));
            return;
        }
        List<String> newBanned = FilterImporter.onlyNew(banned, plugin.getConfig().getStringList(RuleList.BANNED_WORDS.path()));
        List<String> newAllowed = FilterImporter.onlyNew(allowed, plugin.getConfig().getStringList(RuleList.ALLOWED_WORDS.path()));
        if (!confirmed) {
            messages.send(sender, "import.preview", counts(name, label, newBanned.size(), newAllowed.size(),
                    banned.size() - newBanned.size() + allowed.size() - newAllowed.size(), found.skipped()));
            return;
        }
        // The lists are read again under the config lock: only what is still missing is added.
        int[] added = new int[2];
        plugin.editConfig(config -> {
            added[0] = addMissing(config, RuleList.BANNED_WORDS.path(), banned);
            added[1] = addMissing(config, RuleList.ALLOWED_WORDS.path(), allowed);
            return added[0] + added[1] > 0;
        });
        if (added[0] + added[1] == 0) {
            messages.send(sender, "import.nothing-new", Map.of("plugin", name));
            return;
        }
        messages.send(sender, "import.done", counts(name, label, added[0], added[1],
                banned.size() - added[0] + allowed.size() - added[1], found.skipped()));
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
