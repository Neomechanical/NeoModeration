package com.neomechanical.neomoderation.commands.subcommands;

import com.neomechanical.neomoderation.NeoModerationPlugin;
import com.neomechanical.neomoderation.Permissions;
import com.neomechanical.neomoderation.commands.SubCommand;
import org.bukkit.command.CommandSender;

import java.util.List;
import java.util.Locale;
import java.util.Map;

/** /nmod lock [on|off]: chat stops for everyone without the bypass permission. */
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
        if (!plugin.settings().raid().enabled()) {
            plugin.messages().send(sender, "raid.disabled", Map.of("label", label));
            return;
        }
        String word = args.length >= 2 ? args[1].toLowerCase(Locale.ROOT) : "";
        boolean lock;
        if (args.length > 2 || !List.of("", "on", "off").contains(word)) {
            plugin.messages().send(sender, "raid.lock.usage", Map.of("label", label));
            return;
        }
        lock = word.isEmpty() ? !plugin.raid().locked() : word.equals("on");
        plugin.raid().setLocked(lock);
        plugin.messages().send(sender, lock ? "raid.lock.on" : "raid.lock.off", Map.of("label", label));
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, String[] args) {
        return args.length == 2 ? SubCommand.filterPrefix(args[1], "on", "off") : List.of();
    }
}
