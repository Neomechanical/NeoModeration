package com.neomechanical.neomoderation.commands.subcommands;

import com.neomechanical.neomoderation.NeoModerationPlugin;
import com.neomechanical.neomoderation.commands.SubCommand;
import com.neomechanical.neomoderation.config.ConfigPaths;
import com.neomechanical.neomoderation.config.ModerationMode;
import com.neomechanical.neomoderation.config.ModerationSettings;
import com.neomechanical.neomoderation.config.SurfaceSettings;
import com.neomechanical.neomoderation.messages.MenuRenderer;
import com.neomechanical.neomoderation.messages.MessageService;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * What local rules do with a match in chat (stars, or block the message), and
 * where else they apply: signs, books, anvil renames and message commands. Bare
 * {@code /nmod surface} shows one row per surface with a clickable button for
 * each setting, the current one highlighted.
 */
public class SurfaceCmd implements SubCommand {
    private static final String CHAT = "chat";
    /**
     * What a match in chat can get here. Chat has no "off" or "monitor" of its own: alerting only is
     * {@code /nmod mode}, which signs, books and links follow too.
     */
    private static final List<String> CHAT_MODES = List.of("censor", "block");

    private final NeoModerationPlugin plugin;

    public SurfaceCmd(NeoModerationPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public String getName() {
        return "surface";
    }

    @Override
    public List<String> getAliases() {
        return List.of("surfaces");
    }

    @Override
    public void execute(CommandSender sender, String label, String[] args) {
        MessageService messages = plugin.messages();
        if (args.length < 2) {
            showSurfaces(sender, label);
            return;
        }
        String target = args[1].trim().toLowerCase(Locale.ROOT);
        String mode = args.length == 3 ? args[2].trim().toLowerCase(Locale.ROOT) : "";
        if (CHAT.equals(target)) {
            setChat(sender, label, mode);
            return;
        }
        boolean validTarget = "all".equals(target) || SurfaceSettings.SURFACE_NAMES.contains(target);
        if (args.length != 3 || !validTarget || !SurfaceSettings.SurfaceMode.isValid(mode)) {
            messages.send(sender, "surface.usage", Map.of("label", label));
            return;
        }
        plugin.editConfig(config -> {
            for (String surface : "all".equals(target) ? SurfaceSettings.SURFACE_NAMES : List.of(target)) {
                config.set(ConfigPaths.SURFACES + surface, mode);
            }
            return true;
        });
        sayUpdated(sender, label, target, mode);
    }

    private void setChat(CommandSender sender, String label, String mode) {
        if (!CHAT_MODES.contains(mode)) {
            plugin.messages().send(sender, "surface.chat-usage", Map.of("label", label));
            return;
        }
        boolean stars = "censor".equals(mode);
        plugin.setConfig(ConfigPaths.CHAT_CENSOR, stars);
        sayUpdated(sender, label, CHAT, mode);
        if (stars && plugin.settings().mode() == ModerationMode.MONITOR) {
            if (!(sender instanceof Player)) {  // a player reads it in the list that was just shown
                plugin.messages().send(sender, "surface.chat-row-monitor");
            }
        } else if (stars) {
            // The signed original travels with the changed line, and the game shows it to whoever points at the mark.
            plugin.messages().send(sender, "surface.chat-stars-note", Map.of("label", label));
        }
    }

    private void sayUpdated(CommandSender sender, String label, String target, String mode) {
        MessageService messages = plugin.messages();
        messages.send(sender, "surface.updated", Map.of(
                "surface", messages.text(sender, "surface.name." + target),
                "mode", messages.text(sender, "surface.mode." + mode)));
        if (sender instanceof Player) {
            showSurfaces(sender, label);
        }
    }

    private void showSurfaces(CommandSender sender, String label) {
        MessageService messages = plugin.messages();
        SurfaceSettings surfaces = plugin.settings().surfaces();
        List<MenuRenderer.Line> lines = new ArrayList<>();
        lines.add(MenuRenderer.text(messages.text(sender, "surface.title")));
        lines.add(chatRow(sender, label));
        for (String surface : SurfaceSettings.SURFACE_NAMES) {
            lines.add(settingRow(sender, label, surface, SurfaceSettings.MODE_NAMES,
                    surfaces.modeFor(surface).name().toLowerCase(Locale.ROOT)));
        }
        lines.add(row(sender, label, "all", "surface.all-row", SurfaceSettings.MODE_NAMES, null).forConsole(null));
        lines.add(MenuRenderer.text(messages.format(sender, "surface.commands",
                Map.of("commands", String.join(", ", surfaces.scannedCommands())))));
        lines.add(MenuRenderer.consoleOnly(messages.format(sender, "surface.usage", Map.of("label", label))));
        messages.sendMenu(sender, lines);
    }

    /** Chat's own setting, or why it does not apply: chat is not checked, or local rules only alert staff. */
    private MenuRenderer.Line chatRow(CommandSender sender, String label) {
        ModerationSettings settings = plugin.settings();
        if (!settings.scanAsyncChat() || settings.mode() == ModerationMode.MONITOR) {
            return MenuRenderer.text(plugin.messages().text(sender,
                    settings.scanAsyncChat() ? "surface.chat-row-monitor" : "surface.chat-row-off"));
        }
        return settingRow(sender, label, CHAT, CHAT_MODES, settings.chatCensorLocal() ? "censor" : "block");
    }

    /** One surface's row; the console cannot click a button, so it reads the setting in words. */
    private MenuRenderer.Line settingRow(CommandSender sender, String label, String surface, List<String> modes,
                                         String current) {
        MessageService messages = plugin.messages();
        return row(sender, label, surface, "surface.row", modes, current).forConsole(
                messages.format(sender, "surface.row", Map.of("surface", messages.text(sender, "surface.name." + surface)))
                        + messages.text(sender, "surface.mode." + current));
    }

    private MenuRenderer.Line row(CommandSender sender, String label, String surface, String rowKey, List<String> modes,
                                  String current) {
        MessageService messages = plugin.messages();
        String name = messages.text(sender, "surface.name." + surface);
        List<MenuRenderer.Button> parts = new ArrayList<>();
        parts.add(new MenuRenderer.Button(messages.format(sender, rowKey, Map.of("surface", name)), "", "",
                MenuRenderer.ClickAction.NONE));
        for (String mode : modes) {
            Map<String, String> values = Map.of("surface", name, "mode", messages.text(sender, "surface.mode." + mode));
            parts.add(new MenuRenderer.Button(
                    messages.format(sender, mode.equals(current) ? "surface.button-current" : "surface.button", values),
                    "/" + label + " surface " + surface + " " + mode,
                    messages.format(sender, "surface.button-hover", values),
                    MenuRenderer.ClickAction.RUN));
        }
        return MenuRenderer.buttons(parts);
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, String[] args) {
        if (args.length == 2) {
            return SubCommand.filterPrefix(args[1], CHAT, "sign", "book", "anvil", "command", "all");
        }
        if (args.length == 3) {
            return SubCommand.filterPrefix(args[2], CHAT.equalsIgnoreCase(args[1])
                    ? CHAT_MODES.toArray(String[]::new) : new String[]{"off", "monitor", "censor", "block"});
        }
        return List.of();
    }
}
