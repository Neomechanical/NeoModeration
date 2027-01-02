package com.neomechanical.neomoderation.commands;

import com.neomechanical.neomoderation.NeoModerationPlugin;
import com.neomechanical.neomoderation.config.InputLimits;
import com.neomechanical.neomoderation.messages.MessageService;
import com.neomechanical.neomoderation.moderation.CloudPlanWatch;
import org.bukkit.command.CommandSender;

import java.util.Arrays;
import java.util.Map;

/** An API key typed into a command ({@code /nmod key}, {@code /nmod setup}): read and checked in one place. */
public final class ApiKeyArgument {
    /** Typed after the key, it saves a key that takes the place of the server's free checks. */
    private static final String CONFIRM = "confirm";

    private ApiKeyArgument() {
    }

    /**
     * The key typed from {@code args[from]} on, without a closing "confirm", or null once the sender was told why
     * there is none: {@code usage} runs when nothing was typed.
     */
    public static String read(MessageService messages, CommandSender sender, String[] args, int from, Runnable usage) {
        int to = args.length > from + 1 && confirmed(args) ? args.length - 1 : args.length;
        String apiKey = String.join(" ", Arrays.copyOfRange(args, Math.min(from, to), to)).trim();
        // "confirm" alone, or the "<key>" of the message itself, is a command typed without its key.
        if (apiKey.isEmpty() || CONFIRM.equalsIgnoreCase(apiKey) || apiKey.startsWith("<")) {
            usage.run();
            return null;
        }
        if (!InputLimits.isApiKeyLengthValid(apiKey)) {
            messages.send(sender, "error.api-key-too-long", Map.of("max", String.valueOf(InputLimits.MAX_API_KEY_LENGTH)));
            return null;
        }
        return apiKey;
    }

    /**
     * Whether {@code apiKey} may be saved now. A free plan's checks belong to the key they came with, and that key is
     * shown nowhere, so another key takes its place only once "confirm" follows it; until then the sender is told what
     * it would replace. {@code command} is what was typed before the key, such as "key set".
     */
    public static boolean maySave(NeoModerationPlugin plugin, CommandSender sender, String label, String command,
                                  String[] args, String apiKey) {
        CloudPlanWatch.Snapshot plan = plugin.cloudPlan().current();
        if (plan.state() != CloudPlanWatch.State.FREE_PLAN || apiKey.equals(plugin.settings().api().apiKey())
                || confirmed(args)) {
            return true;
        }
        plugin.messages().send(sender, "key.replaces-free", Map.of("label", label, "command", command));
        if (!plan.status().freePlan().claimed()) {
            plugin.messages().send(sender, "key.keep-free", Map.of("label", label));
        }
        return false;
    }

    private static boolean confirmed(String[] args) {
        return CONFIRM.equalsIgnoreCase(args[args.length - 1]);
    }
}
