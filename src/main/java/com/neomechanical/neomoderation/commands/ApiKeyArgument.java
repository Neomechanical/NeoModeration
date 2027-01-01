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

    private ApiKeyArgument() {
    }

    /**
     * The key typed from {@code args[from]} on, or null once the sender was told why there is none: {@code usage}
     * runs when nothing was typed.
     */
    public static String read(MessageService messages, CommandSender sender, String[] args, int from, Runnable usage) {
        String apiKey = String.join(" ", Arrays.copyOfRange(args, Math.min(from, args.length), args.length)).trim();
        if (apiKey.isEmpty()) {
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
     * Whether saving {@code apiKey} takes this server off its free plan: the plan's checks belong to the key they came
     * with. Asked before the key is saved.
     */
    public static boolean replacesFreeChecks(NeoModerationPlugin plugin, String apiKey) {
        return plugin.cloudPlan().current().state() == CloudPlanWatch.State.FREE_PLAN
                && !apiKey.equals(plugin.settings().api().apiKey());
    }
}
