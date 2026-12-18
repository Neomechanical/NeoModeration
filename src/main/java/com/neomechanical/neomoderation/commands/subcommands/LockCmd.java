package com.neomechanical.neomoderation.commands.subcommands;

import com.neomechanical.neomoderation.NeoModerationPlugin;
import com.neomechanical.neomoderation.Permissions;
import com.neomechanical.neomoderation.commands.SubCommand;
import org.bukkit.command.CommandSender;

import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * /nmod lock [on|off]: chat stops for everyone but staff. A bare {@code lock} only ever locks, so two
 * moderators who run it a second apart do not open chat again; only {@code lock off} opens it.
 */
public class LockCmd implements SubCommand {
    private final NeoModerationPlugin plugin;

    public LockCmd(NeoModerationPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public String getName() {
        return "lock";
    }

    @Override
    public String getPermission() {
        return Permissions.MODERATE;
    }

    @Override
    public void execute(CommandSender sender, String label, String[] args) {
        String word = args.length >= 2 ? args[1].toLowerCase(Locale.ROOT) : "";
        if (args.length > 2 || !List.of("", "on", "off").contains(word)) {
            plugin.messages().send(sender, "raid.lock.usage", Map.of("label", label));
            return;
        }
        if (word.equals("off")) {
            // Works with the raid tools off too, so a lock can never be stuck on.
            plugin.raid().setLocked(false);
            plugin.messages().send(sender, "raid.lock.off", Map.of("label", label));
            return;
        }
        if (!plugin.settings().raid().enabled()) {
            RaidView.sendDisabled(plugin, sender, label);
            return;
        }
        plugin.messages().send(sender, plugin.raid().lock() ? "raid.lock.on" : "raid.lock.already",
                Map.of("label", label));
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, String[] args) {
        return args.length == 2 ? SubCommand.filterPrefix(args[1], "on", "off") : List.of();
    }
}
