package com.neomechanical.neomoderation.commands.subcommands;

import com.neomechanical.neomoderation.NeoModerationPlugin;
import com.neomechanical.neomoderation.Permissions;
import com.neomechanical.neomoderation.commands.SubCommand;
import com.neomechanical.neomoderation.config.ModerationSettings;
import com.neomechanical.neomoderation.messages.MenuRenderer;
import com.neomechanical.neomoderation.messages.MenuRenderer.ClickAction;
import com.neomechanical.neomoderation.messages.MessageService;
import org.bukkit.command.CommandSender;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * The clickable command menu, in pages no longer than the ten lines of chat Minecraft shows once a command has run.
 * The first opens with one line on what is running; the commands a new owner needs first come first, and a reader
 * sees only those they may use. Layout lives here; every word comes from the locale.
 */
public class HelpCmd implements SubCommand {
    /** Lines of chat in view after a command. */
    static final int LINES = 10;
    /** Every command, in the order the pages show them. */
    private static final List<String> ORDER = List.of(
            "test", "word", "allow", "url", "action", "surface", "cases", "discord",
            "status", "mode", "doctor", "mute", "unmute", "lock", "slow", "ai", "setup",
            "preset", "cloudmode", "usage", "privacy", "import", "key", "reload", "on", "off");
    /**
     * Commands safe to run with no arguments: a click runs them. State-changing
     * toggles (on/off) stay out: a stray click must never disable protection.
     */
    private static final List<String> RUN_COMMANDS = List.of(
            "ai", "status", "mode", "cloudmode", "preset", "surface", "doctor", "cases", "usage", "privacy",
            "reload", "discord");

    private final NeoModerationPlugin plugin;
    private final Map<String, SubCommand> commands;

    public HelpCmd(NeoModerationPlugin plugin, Map<String, SubCommand> commands) {
        this.plugin = plugin;
        this.commands = commands;
    }

    @Override
    public String getName() {
        return "help";
    }

    @Override
    public String getPermission() {
        return Permissions.MODERATE;
    }

    @Override
    public void execute(CommandSender sender, String label, String[] args) {
        List<String> visible = ORDER.stream()
                .filter(name -> commands.get(name) != null && sender.hasPermission(commands.get(name).getPermission()))
                .toList();
        // Two lines of each page are the summary (or one more command) and the way to the next page.
        int first = LINES - 2;
        int rest = LINES - 1;
        int pages = visible.size() <= first ? 1 : 1 + (visible.size() - first + rest - 1) / rest;
        int page = Math.min(pageAsked(args), pages);
        int from = page == 1 ? 0 : first + (page - 2) * rest;
        int to = Math.min(visible.size(), page == 1 ? first : from + rest);

        List<MenuRenderer.Line> lines = new ArrayList<>();
        if (page == 1 && !afterTypo(args)) {
            lines.add(MenuRenderer.text(summary(sender)));
        }
        for (String name : visible.subList(from, to)) {
            lines.add(entry(sender, label, name));
        }
        lines.add(pages == 1 ? MenuRenderer.text(plugin.messages().text(sender, "help.hint"))
                : pageLine(sender, label, page, pages));
        plugin.messages().sendMenu(sender, lines);
    }

    /**
     * The page named anywhere in {@code args}: the dispatcher passes the subcommand's own name too ("/nmod help 2"
     * arrives as {"help", "2"}, "/nmod 2" as {"2"}).
     */
    private static int pageAsked(String[] args) {
        for (String arg : args) {
            if (arg.matches("[1-9]")) {
                return Integer.parseInt(arg);
            }
        }
        return 1;
    }

    /** The menu follows the line that names a command that does not exist, which must stay in view. */
    private boolean afterTypo(String[] args) {
        return args.length > 0 && !args[0].matches("\\d+") && !getName().equalsIgnoreCase(args[0]);
    }

    private String summary(CommandSender sender) {
        MessageService messages = plugin.messages();
        ModerationSettings settings = plugin.settings();
        return messages.format(sender, "help.summary", Map.of(
                "version", plugin.getDescription().getVersion(),
                "mode", settings.enabled() ? StatusCmd.modeLabel(messages, sender, settings.mode())
                        : messages.text(sender, "label.off"),
                "total", String.valueOf(plugin.monitorStats().total())));
    }

    private MenuRenderer.Line entry(CommandSender sender, String label, String name) {
        MessageService messages = plugin.messages();
        String usage = messages.text(sender, "help.usage." + name).replace("/nmod", "/" + label);
        String description = messages.text(sender, "help.desc." + name);
        boolean runs = RUN_COMMANDS.contains(name);
        return MenuRenderer.entry(
                messages.format(sender, "help.entry-usage", Map.of("usage", usage)),
                messages.format(sender, "help.entry-desc", Map.of("desc", description)),
                messages.format(sender, "help.entry-hover", Map.of("usage", usage, "desc", description)),
                "/" + label + " " + name + (runs ? "" : " "), runs ? ClickAction.RUN : ClickAction.SUGGEST);
    }

    /** "Page 1 of 3" and a button to the next page; the last one leads back to the first. */
    private MenuRenderer.Line pageLine(CommandSender sender, String label, int page, int pages) {
        MessageService messages = plugin.messages();
        int next = page == pages ? 1 : page + 1;
        String command = "/" + label + " help " + next;
        Map<String, String> values = Map.of("page", String.valueOf(page), "pages", String.valueOf(pages),
                "command", command);
        return MenuRenderer.buttons(List.of(
                new MenuRenderer.Button(messages.format(sender, "help.pages", values), "", "", ClickAction.NONE),
                new MenuRenderer.Button(messages.text(sender, page == 1 ? "help.more" : next == 1 ? "help.first" : "help.next"),
                        command, messages.format(sender, "help.entry-hover", Map.of("usage", command, "desc", "")),
                        ClickAction.RUN)))
                .forConsole(messages.format(sender, "help.pages", values));
    }
}
