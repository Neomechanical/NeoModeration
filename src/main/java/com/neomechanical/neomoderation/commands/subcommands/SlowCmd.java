package com.neomechanical.neomoderation.commands.subcommands;

import com.neomechanical.neomoderation.NeoModerationPlugin;
import com.neomechanical.neomoderation.Permissions;
import com.neomechanical.neomoderation.commands.SubCommand;
import com.neomechanical.neomoderation.moderation.RaidControls;
import org.bukkit.command.CommandSender;

import java.util.List;
import java.util.Locale;
import java.util.Map;

/** /nmod slow <seconds|off>: each player may chat once per that many seconds. */
public class SlowCmd implements SubCommand {
    private final NeoModerationPlugin plugin;

    public SlowCmd(NeoModerationPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public String getName() {
        return "slow";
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
        if (args.length != 2) {
            plugin.messages().send(sender, "raid.slow.usage", Map.of("label", label, "max", String.valueOf(RaidControls.MAX_SLOW_SECONDS)));
            return;
        }
        String word = args[1].toLowerCase(Locale.ROOT);
        int seconds;
        if (word.equals("off")) {
            seconds = 0;
        } else {
            try {
                seconds = Integer.parseInt(word);
            } catch (NumberFormatException notANumber) {
                seconds = -1;
            }
            if (seconds < 0 || seconds > RaidControls.MAX_SLOW_SECONDS) {
                plugin.messages().send(sender, "raid.slow.usage", Map.of("label", label, "max", String.valueOf(RaidControls.MAX_SLOW_SECONDS)));
                return;
            }
        }
        plugin.raid().setSlowSeconds(seconds);
        if (seconds == 0) {
            plugin.messages().send(sender, "raid.slow.off", Map.of("label", label));
        } else {
            plugin.messages().send(sender, "raid.slow.on", Map.of("seconds", String.valueOf(seconds)));
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, String[] args) {
        return args.length == 2 ? SubCommand.filterPrefix(args[1], "off", "3", "5", "10", "30") : List.of();
    }
}
