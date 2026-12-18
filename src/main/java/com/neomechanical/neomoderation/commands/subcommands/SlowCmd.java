package com.neomechanical.neomoderation.commands.subcommands;

import com.neomechanical.neomoderation.NeoModerationPlugin;
import com.neomechanical.neomoderation.Permissions;
import com.neomechanical.neomoderation.commands.DurationParser;
import com.neomechanical.neomoderation.commands.SubCommand;
import com.neomechanical.neomoderation.moderation.RaidControls;
import org.bukkit.command.CommandSender;

import java.util.List;
import java.util.Locale;
import java.util.Map;

/** /nmod slow <time|off>: each player may chat once per that long, such as 5 (seconds) or 1m. */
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
        String word = args.length == 2 ? args[1].toLowerCase(Locale.ROOT) : "";
        if (word.equals("off") || word.equals("0")) {
            // Works with the raid tools off too, so a slow mode can never be stuck on.
            plugin.raid().setSlowSeconds(0);
            plugin.messages().send(sender, "raid.slow.off", Map.of("label", label));
            return;
        }
        if (!plugin.settings().raid().enabled()) {
            RaidView.sendDisabled(plugin, sender, label);
            return;
        }
        int seconds;
        try {
            seconds = word.isEmpty() ? 0 : DurationParser.parseSeconds(word, 0);
        } catch (IllegalArgumentException notADuration) {
            seconds = 0;
        }
        if (seconds < 1 || seconds > RaidControls.MAX_SLOW_SECONDS) {
            plugin.messages().send(sender, "raid.slow.usage", Map.of("label", label,
                    "max", DurationParser.format(RaidControls.MAX_SLOW_SECONDS)));
            return;
        }
        plugin.raid().setSlowSeconds(seconds);
        plugin.messages().send(sender, "raid.slow.on", Map.of("duration", DurationParser.format(seconds)));
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, String[] args) {
        return args.length == 2 ? SubCommand.filterPrefix(args[1], "off", "3", "5", "10", "30", "1m") : List.of();
    }
}
