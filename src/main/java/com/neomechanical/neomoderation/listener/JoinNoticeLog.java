package com.neomechanical.neomoderation.listener;

import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.UUID;

/**
 * When each player last saw the join notice, kept in {@code join-notices.yml} in the plugin's data folder (player id
 * to epoch milliseconds). Only the id and the time are stored, never a name or an address.
 */
final class JoinNoticeLog {
    static final String FILE = "join-notices.yml";
    private static final long DAY_MS = 24L * 60 * 60 * 1000;

    private final File file;
    private final YamlConfiguration data;

    JoinNoticeLog(File dataFolder) {
        this.file = new File(dataFolder, FILE);
        this.data = file.isFile() ? YamlConfiguration.loadConfiguration(file) : new YamlConfiguration();
    }

    /**
     * True, and recorded, when {@code player} is due the notice at {@code now}: never shown, shown on every join,
     * or last shown {@code intervalDays} or more ago. Safe to call from several threads.
     */
    synchronized boolean claim(UUID player, long now, boolean everyJoin, int intervalDays) {
        String key = player.toString();
        long last = data.getLong(key, 0L);
        boolean due = everyJoin || last <= 0 || now - last >= intervalDays * DAY_MS;
        if (due) {
            data.set(key, now);
        }
        return due;
    }

    /** Gives back a claim whose notice never reached the player (they left first). */
    synchronized void release(UUID player, boolean everyJoin, long before) {
        data.set(player.toString(), before > 0 && !everyJoin ? before : null);
    }

    synchronized long lastShown(UUID player) {
        return data.getLong(player.toString(), 0L);
    }

    /** Off the main thread. */
    synchronized void save() throws IOException {
        File folder = file.getParentFile();
        if (folder != null && !folder.exists()) {
            folder.mkdirs();
        }
        data.save(file);
    }
}
