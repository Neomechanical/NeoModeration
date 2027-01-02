package com.neomechanical.neomoderation.commands.subcommands;

import com.neomechanical.neomoderation.NeoModerationPlugin;
import com.neomechanical.neomoderation.commands.SubCommand;
import org.bukkit.command.CommandSender;

import java.util.Map;

public class ReloadCmd implements SubCommand {
    private final NeoModerationPlugin plugin;

    public ReloadCmd(NeoModerationPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public String getName() {
        return "reload";
    }

    @Override
    public void execute(CommandSender sender, String label, String[] args) {
        plugin.reloadEverything();
        String fault = plugin.configFault();
        if (fault == null) {
            plugin.messages().send(sender, "reload.done");
        } else {
            plugin.messages().send(sender, "reload.config-fault", Map.of("label", label, "where", fault));
        }
    }
}
