package com.neomechanical.neomoderation.moderation;

import com.neomechanical.neomoderation.commands.DurationParser;
import com.neomechanical.neomoderation.config.RaidSettings;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The raid tools' state and rules: a chat lock, a slow mode and the newcomer delay.
 * Nothing here is saved; a restart ends a lock and a slow mode. With
 * {@link RaidSettings#enabled()} off every check passes, whatever was set.
 */
public final class RaidControls {
    public static final int MAX_SLOW_SECONDS = 3600;
    public enum Kind { ALLOWED, LOCKED, SLOW, NEWCOMER_CHAT, NEWCOMER_LINK }

    /** What to do with a message; {@code seconds} is the wait that is left, for the kinds that have one. */
    public record Verdict(Kind kind, int seconds) {
        public static final Verdict ALLOWED = new Verdict(Kind.ALLOWED, 0);

        public boolean blocked() {
            return kind != Kind.ALLOWED;
        }

        /** The locale key of the line that tells the player why. */
        public String messageKey() {
            return "raid.blocked." + kind.name().toLowerCase(Locale.ROOT);
        }

        /** The values of that line: the wait as "1s" or "4m 30s", never "1 seconds". */
        public Map<String, String> messageValues() {
            return Map.of("duration", DurationParser.remaining(seconds));
        }
    }

    private volatile boolean locked;
    private volatile int slowSeconds;
    private volatile long lastSweep;
    private final ConcurrentHashMap<UUID, Long> lastChat = new ConcurrentHashMap<>();

    public boolean locked() {
        return locked;
    }

    public void setLocked(boolean locked) {
        this.locked = locked;
    }

    /** Locks chat. False when it was locked already: asking twice never opens it. */
    public synchronized boolean lock() {
        boolean changed = !locked;
        locked = true;
        return changed;
    }

    /** Ends the lock and the slow mode, as when the raid tools are switched off. */
    public void clear() {
        locked = false;
        setSlowSeconds(0);
    }

    public int slowSeconds() {
        return slowSeconds;
    }

    /** 0 ends slow mode. */
    public void setSlowSeconds(int seconds) {
        this.slowSeconds = Math.max(0, Math.min(MAX_SLOW_SECONDS, seconds));
        if (this.slowSeconds == 0) {
            lastChat.clear();
        }
    }

    /**
     * Judges one message of a player who has no bypass. {@code firstPlayedMillis} is when they first
     * joined this server; 0 or less is unknown and read as not new, so the delay can never hold someone
     * for good. A link the server allows ({@code allowedUrls}) is not held back from a new player.
     */
    public Verdict check(UUID player, String message, RaidSettings settings, List<String> allowedUrls,
                         long firstPlayedMillis, long now) {
        if (!settings.enabled()) {
            return Verdict.ALLOWED;
        }
        if (locked) {
            return new Verdict(Kind.LOCKED, 0);
        }
        long age = firstPlayedMillis <= 0 ? Long.MAX_VALUE : Math.max(0, now - firstPlayedMillis);
        int chatDelay = settings.newcomerChatDelaySeconds();
        if (chatDelay > 0 && age < chatDelay * 1000L) {
            return new Verdict(Kind.NEWCOMER_CHAT, remaining(chatDelay * 1000L - age));
        }
        int linkDelay = settings.newcomerLinkDelaySeconds();
        if (linkDelay > 0 && age < linkDelay * 1000L && postsLink(message, allowedUrls)) {
            return new Verdict(Kind.NEWCOMER_LINK, remaining(linkDelay * 1000L - age));
        }
        int slow = slowSeconds;
        if (slow > 0) {
            long[] wait = new long[1];
            lastChat.compute(player, (id, last) -> {
                if (last != null && waiting(last, now, slow)) {
                    wait[0] = slow * 1000L - (now - last);
                    return last;
                }
                return now;
            });
            if (wait[0] > 0) {
                return new Verdict(Kind.SLOW, remaining(wait[0]));
            }
        }
        return Verdict.ALLOWED;
    }

    /**
     * A player left. Their slow-mode wait is kept until it has run out, so leaving and rejoining does not
     * reset it; waits that have run out are dropped here, at most once per slow-mode interval.
     */
    public void forget(UUID player, long now) {
        int slow = slowSeconds;
        lastChat.computeIfPresent(player, (id, last) -> slow > 0 && waiting(last, now, slow) ? last : null);
        if (slow > 0 && !waiting(lastSweep, now, slow)) {
            lastSweep = now;
            // Only a wait that has run out: a message written after this thread read its clock is from the
            // future here and must stay, or the sweep would let that player speak again at once.
            lastChat.values().removeIf(last -> last <= now && now - last >= slow * 1000L);
        }
    }

    /** How many players' last messages are remembered. */
    int waits() {
        return lastChat.size();
    }

    /** A clock set back must hold nobody for the size of the step: a time from the future has run out. */
    private static boolean waiting(long last, long now, int slowSeconds) {
        return now >= last && now - last < slowSeconds * 1000L;
    }

    private static boolean postsLink(String message, List<String> allowedUrls) {
        if (message == null) {
            return false;
        }
        // An allowed address is kept as the admin typed it ("MyServer.net"), so both sides are compared in lower case.
        List<String> allowed = allowedUrls == null ? List.of()
                : allowedUrls.stream().map(url -> url.toLowerCase(Locale.ROOT)).toList();
        return MinecraftThreatDetector.matchesUrlOrIp(ServerAdDetector.mask(message.toLowerCase(Locale.ROOT), allowed));
    }

    private static int remaining(long millis) {
        return (int) Math.max(1, (millis + 999) / 1000);
    }
}
