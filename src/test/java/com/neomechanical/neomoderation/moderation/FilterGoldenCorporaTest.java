package com.neomechanical.neomoderation.moderation;

import com.neomechanical.neomoderation.config.BukkitConfigView;
import com.neomechanical.neomoderation.config.OfflineModerationSettings;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * The word filter's verdict on every line of the review corpora (rounds 3 to 13) must not change in a refactor.
 *
 * <p>The corpora hold slurs and live in a private repository, so this repository keeps only a snapshot of hashes:
 * per line and mode a short hash of the line, and a short hash of the verdict (the reason {@code evaluate} gives and
 * the text {@code censor} returns). The test reads the corpora from {@code NEOMOD_REVIEW_CORPORA} (default
 * {@code ../neomoderation-release/review-corpora}) and is skipped where they are absent. A deliberate change of
 * a verdict re-records the snapshot with {@code -Dgolden.record=true}, and the diff shows how many lines moved.</p>
 */
class FilterGoldenCorporaTest {

    private static final Path SNAPSHOT = Path.of("src/test/resources/golden/verdicts.tsv");
    private static final Pattern GAME_LANGUAGE = Pattern.compile("[a-z]{2}_[a-z]{2}");

    @Test
    void everyCorpusLineKeepsItsVerdict() throws Exception {
        Path corpora = Path.of(System.getenv().getOrDefault("NEOMOD_REVIEW_CORPORA",
                "../neomoderation-release/review-corpora"));
        assumeTrue(Files.isDirectory(corpora), "review corpora not found: " + corpora);

        Map<String, String> actual = verdicts(corpora);
        if (Boolean.getBoolean("golden.record")) {
            StringBuilder out = new StringBuilder();
            actual.forEach((key, verdict) -> out.append(key).append('\t').append(verdict).append('\n'));
            Files.writeString(SNAPSHOT, out.toString(), StandardCharsets.UTF_8);
            return;
        }
        Map<String, String> expected = new TreeMap<>();
        for (String row : Files.readAllLines(SNAPSHOT, StandardCharsets.UTF_8)) {
            String[] parts = row.split("\t");
            expected.put(parts[0], parts[1]);
        }
        List<String> moved = new ArrayList<>();
        expected.forEach((key, verdict) -> {
            if (!verdict.equals(actual.get(key))) {
                moved.add(key);
            }
        });
        assertEquals(expected.size(), actual.size(), "lines in the corpora and in the snapshot differ");
        assertEquals(List.of(), moved.subList(0, Math.min(moved.size(), 20)),
                moved.size() + " corpus lines changed their verdict (first 20 keys shown)");
    }

    private static Map<String, String> verdicts(Path corpora) throws Exception {
        OfflineModerationSettings plain = shipped(false);
        OfflineModerationSettings trusted = shipped(true);
        Map<String, String> verdicts = new TreeMap<>();
        for (Path file : corpusFiles(corpora)) {
            for (String row : Files.readAllLines(file, StandardCharsets.UTF_8)) {
                if (row.isBlank() || row.startsWith("#")) {
                    continue;
                }
                String[] cells = row.split("\t", -1);
                boolean hasSpeaker = cells.length > 1 && GAME_LANGUAGE.matcher(cells[0]).matches();
                String speaker = hasSpeaker ? cells[0] : null;
                for (int i = hasSpeaker ? 1 : 0; i < cells.length; i++) {
                    if (cells[i].isBlank()) {
                        continue;
                    }
                    record(verdicts, "d", speaker, cells[i], plain);
                    record(verdicts, "t", speaker, cells[i], trusted);
                }
            }
        }
        return verdicts;
    }

    private static void record(Map<String, String> verdicts, String mode, String speaker, String message,
                               OfflineModerationSettings settings) throws Exception {
        String reason = OfflineModerationEngine.evaluate(message, settings, speaker).reason();
        String censored = OfflineModerationEngine.censor(message, settings, speaker);
        verdicts.put(hash(mode + "|" + speaker + "|" + message, 10), hash(reason + "|" + censored, 6));
    }

    private static List<Path> corpusFiles(Path corpora) throws IOException {
        try (Stream<Path> walk = Files.walk(corpora)) {
            return walk.filter(p -> p.toString().endsWith(".tsv") && p.toString().contains("/r"))
                    .sorted().toList();
        }
    }

    private static OfflineModerationSettings shipped(boolean trust) throws Exception {
        YamlConfiguration config = new YamlConfiguration();
        config.loadFromString(Files.readString(Path.of("src/main/resources/config.yml")));
        config.set("moderation.offline.trustPlayerLanguage", trust);
        return OfflineModerationSettings.from(new BukkitConfigView(config));
    }

    private static String hash(String value, int length) throws Exception {
        byte[] digest = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
        StringBuilder hex = new StringBuilder();
        for (byte b : digest) {
            hex.append(String.format("%02x", b));
        }
        return hex.substring(0, length);
    }
}
