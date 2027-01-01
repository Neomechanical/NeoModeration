package com.neomechanical.neomoderation.listing;

import com.neomechanical.neomoderation.NeoModerationPlugin;
import com.neomechanical.neomoderation.commands.NeoModerationCommand;
import com.neomechanical.neomoderation.moderation.ChatModerationCoordinator;
import org.bukkit.Server;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * The Modrinth, Hangar and SpigotMC listing text in {@code assets/listing}, held to the
 * Neomechanical design system's writing rules (DESIGN.md section 6) and to the plugin's code.
 */
class ListingCopyTest {

    private static final Path DIR = Path.of("assets", "listing");
    private static final Path SUMMARY = DIR.resolve("summary.txt");
    private static final Map<Path, String> PAGES = Map.of(
            DIR.resolve("modrinth.md"), "neomoderation_modrinth",
            DIR.resolve("hangar.md"), "neomoderation_hangar",
            DIR.resolve("spigotmc.bbcode"), "neomoderation_spigot",
            DIR.resolve("curseforge.md"), "neomoderation_curseforge");

    /** The hosting partner's link, the heading that names it a partner, and the line that says we earn from it, on every page that carries it. */
    private static final String PARTNER_LINK = "https://realisticnode.com/neomoderation";
    private static final String PARTNER_HEADING = "Hosting partner";
    private static final String PARTNER_DISCLOSURE = "We earn a share if you buy through this link.";
    private static final String SPIGOT_PARTNER_SECTION = "\n\n[SIZE=5][B]" + PARTNER_HEADING + "[/B][/SIZE]\n\nNeed a server host? [URL='" + PARTNER_LINK
            + "']RealisticNode[/URL] hosts Minecraft servers; the code NEOMODERATION takes 10% off. "
            + PARTNER_DISCLOSURE + "\n";

    /** SpigotMC's tag line field, the shortest of the three sites' summary fields. */
    private static final int SUMMARY_LIMIT = 100;

    /**
     * Modrinth's summary, which its search reads with the title and nothing else, so it carries the words server
     * owners search for. On 20 Oct 2026 the plugin was absent from Modrinth's results for "chat moderation", "word
     * filter", "censor" and "anti advertising" while the shared summary lacked them.
     */
    private static final Path MODRINTH_SUMMARY = DIR.resolve("summary-modrinth.txt");
    private static final int MODRINTH_SUMMARY_LIMIT = 256;
    /** Hangar's own summary field (its validations allow 120 characters). */
    private static final Path HANGAR_SUMMARY = DIR.resolve("summary-hangar.txt");
    private static final int HANGAR_SUMMARY_LIMIT = 120;
    private static final List<String> MODRINTH_SEARCH_WORDS = List.of("chat moderation", "chat filter",
            "word filter", "anti-swear", "profanity", "censor", "slurs", "anti-spam", "anti-advertising",
            "server ads", "scam links");

    /**
     * A command written as code, the argument after it, and any alternatives that follow it:
     * {@code `/nmod preset family`, `community` or `minimal`}.
     */
    private static final Pattern COMMAND =
            Pattern.compile("`/nmod (\\w+)(?: ([^`\\s]+))?`((?:(?:, | or )`[^`/][^`]*`)*)");
    private static final Pattern CODE = Pattern.compile("`([^`]+)`");

    /** DESIGN.md section 6: words for one to nine in prose. */
    private static final String[] NUMBER_WORDS =
            {"zero", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine"};

    /** DESIGN.md section 6, as neomechanical-platform's tests/public-copy-voice.test.js reads it. */
    private static final Map<String, Pattern> WRITING_RULES = new LinkedHashMap<>();

    static {
        WRITING_RULES.put("antithesis", Pattern.compile("(—|--|,)\\s*(not|never)\\s+\\w|\\brather than\\b"
                + "|\\bnot just\\b[^.]{0,60}\\bbut\\b|\\bisn['’]t\\s+(just\\s+)?\\w+[^.]{0,40},\\s*it['’]s\\b",
                Pattern.CASE_INSENSITIVE));
        WRITING_RULES.put("aphorism", Pattern.compile("\\b(is|are|was|were)\\s+not\\s+(a|an|the)\\s+\\w+\\.\\s"));
        WRITING_RULES.put("virtue signalling", Pattern.compile("\\b(published anyway|the ones we lose"
                + "|including the losses|we publish every one|whether or not we liked|nothing is averaged"
                + "|in the open\\b|we publish the record|results that flatter)", Pattern.CASE_INSENSITIVE));
        WRITING_RULES.put("spaced dash", Pattern.compile("[\\w)'\"’”%]\\s+[—–]\\s+[\\w('\"‘“$]"));
        WRITING_RULES.put("arrow", Pattern.compile("→"));
        WRITING_RULES.put("middle dot", Pattern.compile(" · "));
        WRITING_RULES.put("colon flourish", Pattern.compile(":\\s+(the|a|an)\\s+\\w+[^.<>{}\"]{40,}\\."));
        WRITING_RULES.put("sign-in words", Pattern.compile("\\blog ?(in|out)\\b|\\blogin\\b", Pattern.CASE_INSENSITIVE));
        WRITING_RULES.put("company name", Pattern.compile("NeoMechanical"));
        WRITING_RULES.put("American spelling", Pattern.compile("\\b(color|behavior|organization|normalize"
                + "|recognize|analyze|customize|center|license)s?\\b", Pattern.CASE_INSENSITIVE));
        // Public copy never names the moderation vendor (tests/no-vendor-mentions.test.js) and makes
        // no claim about detecting minors (tests/docs-categories.test.js).
        WRITING_RULES.put("moderation vendor", Pattern.compile("openai|\\bomni\\b", Pattern.CASE_INSENSITIVE));
        WRITING_RULES.put("minors", Pattern.compile("minor|child|csam|underage", Pattern.CASE_INSENSITIVE));
    }

    @Test
    void summaryIsOneLineThatFitsEverySite() throws IOException {
        String summary = Files.readString(SUMMARY).strip();
        assertFalse(summary.isEmpty(), "the summary is empty");
        assertFalse(summary.contains("\n"), "the summary must be one line");
        assertTrue(summary.length() <= SUMMARY_LIMIT,
                "the summary is " + summary.length() + " characters; SpigotMC takes " + SUMMARY_LIMIT);
    }

    @Test
    void hangarsSummaryIsOneLineThatFits() throws IOException {
        String summary = Files.readString(HANGAR_SUMMARY).strip();
        assertFalse(summary.isEmpty(), "Hangar's summary is empty");
        assertFalse(summary.contains("\n"), "Hangar's summary must be one line");
        assertTrue(summary.length() <= HANGAR_SUMMARY_LIMIT,
                "Hangar's summary is " + summary.length() + " characters; Hangar takes " + HANGAR_SUMMARY_LIMIT);
    }

    @Test
    void modrinthsSummaryCarriesTheSearchWordsAndFits() throws IOException {
        String summary = Files.readString(MODRINTH_SUMMARY).strip();
        assertFalse(summary.contains("\n"), "Modrinth's summary must be one line");
        assertTrue(summary.length() <= MODRINTH_SUMMARY_LIMIT,
                "Modrinth's summary is " + summary.length() + " characters; Modrinth takes " + MODRINTH_SUMMARY_LIMIT);
        for (String words : MODRINTH_SEARCH_WORDS) {
            assertTrue(summary.toLowerCase(Locale.ROOT).contains(words),
                    "Modrinth's summary must say \"" + words + "\": its search reads only the title and the summary");
        }
    }

    @Test
    void everyPageIntroducesTheProductByTheCompany() throws IOException {
        for (Path page : PAGES.keySet()) {
            assertTrue(Files.readString(page).startsWith("NeoModeration by Neomechanical "),
                    page + " must open with \"NeoModeration by Neomechanical\" (DESIGN.md, One company)");
        }
    }

    @Test
    void theThreeSitesSayTheSameThing() throws IOException {
        String modrinth = markdownText(Files.readString(DIR.resolve("modrinth.md")));
        assertEquals(modrinth, markdownText(Files.readString(DIR.resolve("hangar.md"))),
                "hangar.md must say what modrinth.md says");
        assertEquals(modrinth, bbcodeText(withoutPartnerSection(Files.readString(DIR.resolve("spigotmc.bbcode")))),
                "spigotmc.bbcode must say what modrinth.md says, its hosting section aside");
    }

    @Test
    void theHostingLinkIsOnlyWhereTheSiteAllowsItUnderItsPartnerHeadingAndSaysWeEarnFromIt() throws IOException {
        for (Path page : List.of(Path.of("README.md"), DIR.resolve("curseforge.md"), DIR.resolve("spigotmc.bbcode"))) {
            String text = Files.readString(page);
            assertEquals(1, count(text, PARTNER_LINK), page + " must carry the hosting link once");
            assertEquals(1, count(text, PARTNER_HEADING), page + " must name the host a partner once, in the heading");
            assertTrue(text.contains(PARTNER_DISCLOSURE), page + " must say we earn from the hosting link");
        }
        for (String page : List.of("hangar.md", "modrinth.md")) {
            assertFalse(Files.readString(DIR.resolve(page)).toLowerCase(Locale.ROOT).contains("realisticnode"),
                    page + " must not name the host: Hangar bars advertisements, and Modrinth's rules say nothing on it");
        }
    }

    /** SpigotMC's page without its closing hosting section, the one part only that site carries: exactly this, once, last. */
    private static String withoutPartnerSection(String bbcode) {
        assertTrue(bbcode.endsWith(SPIGOT_PARTNER_SECTION), "spigotmc.bbcode must end with its hosting partner section, the line that we earn from it included");
        return bbcode.substring(0, bbcode.length() - SPIGOT_PARTNER_SECTION.length());
    }

    @Test
    void everyCompanyLinkCarriesItsSitesSource() throws IOException {
        Pattern link = Pattern.compile("https://neomechanical\\.com[^\\s)'\\]]*");
        for (Map.Entry<Path, String> page : PAGES.entrySet()) {
            Matcher matcher = link.matcher(Files.readString(page.getKey()));
            int links = 0;
            while (matcher.find()) {
                links++;
                assertTrue(matcher.group().endsWith("?src=" + page.getValue()),
                        page.getKey() + ": " + matcher.group() + " must end with ?src=" + page.getValue());
            }
            assertTrue(links > 0, page.getKey() + " links nowhere on neomechanical.com");
        }
    }

    @Test
    void copyFollowsTheWritingRules() throws IOException {
        List<String> violations = new ArrayList<>();
        List<Path> files = new ArrayList<>(PAGES.keySet());
        files.add(SUMMARY);
        files.add(MODRINTH_SUMMARY);
        files.add(HANGAR_SUMMARY);
        files.add(Path.of("README.md"));
        files.add(Path.of("PRIVACY.md"));
        for (Path file : files) {
            String text = Files.readString(file);
            WRITING_RULES.forEach((rule, pattern) -> {
                Matcher matcher = pattern.matcher(text);
                while (matcher.find()) {
                    violations.add(file + " (" + rule + "): " + matcher.group());
                }
            });
        }
        assertTrue(violations.isEmpty(), () -> "Listing copy breaks DESIGN.md:\n" + String.join("\n", violations));
    }

    @Test
    void everyCommandTheCopyNamesExists() throws IOException {
        CommandSender sender = mock(CommandSender.class);
        when(sender.hasPermission(anyString())).thenReturn(true);
        NeoModerationPlugin plugin = mock(NeoModerationPlugin.class);
        when(plugin.getServer()).thenReturn(mock(Server.class));
        NeoModerationCommand router = new NeoModerationCommand(plugin);
        List<String> commands = router.onTabComplete(sender, null, "nmod", new String[]{""});
        assertFalse(commands.isEmpty(), "the command router listed no subcommands");

        List<String> unknown = new ArrayList<>();
        int named = 0;
        int arguments = 0;
        for (Path page : PAGES.keySet()) {
            String text = codeAsBackticks(Files.readString(page));
            assertEquals(count(text, "/nmod"), count(text, "`/nmod"), page + ": write every /nmod command as code");
            Matcher matcher = COMMAND.matcher(text);
            while (matcher.find()) {
                named++;
                String sub = matcher.group(1).toLowerCase(Locale.ROOT);
                if (!commands.contains(sub)) {
                    unknown.add(page + ": /nmod " + sub);
                    continue;
                }
                List<String> given = new ArrayList<>();
                if (matcher.group(2) != null) {
                    given.add(matcher.group(2));
                }
                Matcher alternative = CODE.matcher(matcher.group(3));
                while (alternative.find()) {
                    given.add(alternative.group(1));
                }
                List<String> choices = given.isEmpty()
                        ? List.of()
                        : router.onTabComplete(sender, null, "nmod", new String[]{sub, ""});
                if (choices.isEmpty()) {
                    // No argument, or a subcommand that takes free text such as a word or an API key.
                    continue;
                }
                for (String argument : given) {
                    arguments++;
                    if (!choices.contains(argument.toLowerCase(Locale.ROOT))) {
                        unknown.add(page + ": /nmod " + sub + " " + argument);
                    }
                }
            }
        }
        assertTrue(named > 0, "the listing names no /nmod commands");
        assertTrue(arguments > 0, "the listing names no /nmod arguments the plugin completes");
        assertTrue(unknown.isEmpty(), () -> "The listing names commands the plugin does not have:\n"
                + String.join("\n", unknown));
    }

    @Test
    void theNumbersInTheCopyComeFromTheCode() throws Exception {
        String readme = markdownText(Files.readString(Path.of("README.md")));

        Field maxWait = ChatModerationCoordinator.class.getDeclaredField("MAX_WAIT_MS");
        maxWait.setAccessible(true);
        String seconds = BigDecimal.valueOf(maxWait.getLong(null), 3).stripTrailingZeros().toPlainString();
        assertTrue(readme.contains("In enforce mode it waits for the answer, at most " + seconds + " seconds."),
                "the README must give ChatModerationCoordinator.MAX_WAIT_MS as " + seconds + " seconds");

        YamlConfiguration config = new YamlConfiguration();
        config.loadFromString(Files.readString(Path.of("src/main/resources/config.yml")));
        int categories = config.getConfigurationSection("moderation.categories").getKeys(false).size();
        Matcher named = Pattern.compile("in (\\w+) categories: ([^.]+)\\.").matcher(readme);
        assertTrue(named.find(), "the README no longer lists the cloud categories");
        assertEquals(categories < NUMBER_WORDS.length ? NUMBER_WORDS[categories] : String.valueOf(categories),
                named.group(1), "config.yml has " + categories + " cloud categories");
        assertEquals(categories, named.group(2).split(", | and ").length,
                "the README must name each of config.yml's cloud categories: " + named.group(2));

        // The free plan's daily allowance is the server's; it is only ever raised, so the copy says "up to".
        List<Path> pages = new ArrayList<>(PAGES.keySet());
        pages.add(Path.of("README.md"));
        for (Path page : pages) {
            String text = Files.readString(page);
            assertTrue(text.contains("up to 2,000 chat messages and 2,160 map pictures a day, with no account and no end date."),
                    page + " must give the free AI checks' daily allowance");
            assertFalse(text.contains("-day trial"), page + ": the free AI checks have no end date, so no page offers a trial");
        }
    }

    /**
     * The game keeps the signed original of a line the server changed and shows it under "Message modified by the
     * server", so a page that offers stars says so; and each page says which versions the release checks ran on.
     */
    @Test
    void everyPageSaysWhoCanReadAStarredWordAndWhichVersionsWereTested() throws IOException {
        List<Path> pages = new ArrayList<>(PAGES.keySet());
        pages.add(Path.of("README.md"));
        for (Path page : pages) {
            String text = Files.readString(page);
            assertTrue(text.contains("Players can still read the original by pointing at the mark beside the line; blocking hides it."),
                    page + " offers stars in chat without saying who can still read the word");
            assertTrue(text.contains("Tested on Paper 1.18.2 to 26.4.1 (26.4.1 is still a beta), and on Spigot, Purpur and Folia 1.21.11."),
                    page + " must say which versions the release checks ran on");
        }
    }

    /** Few visitors read a longer page past its second bullet. */
    @Test
    void aStorePageIsShortEnoughToReadToTheEnd() throws IOException {
        for (String page : List.of("modrinth.md", "hangar.md")) {
            int words = markdownText(Files.readString(DIR.resolve(page))).split(" ").length;
            assertTrue(words <= 400, page + " has " + words + " words");
        }
    }

    /** The words of a Markdown page, without its markup or its pictures (a store with no gallery shows one in the page). */
    private static String markdownText(String markdown) {
        return words(markdown
                .replaceAll("!\\[[^\\]]*\\]\\([^)]+\\)", "")
                .replaceAll("\\[([^\\]]+)\\]\\([^)]+\\)", "$1")
                .replaceAll("(?m)^(#+|-|\\d+\\.)\\s+", "")
                .replace("`", ""));
    }

    /** The words of a BBCode page, without its markup. */
    private static String bbcodeText(String bbcode) {
        return words(bbcode
                .replaceAll("\\[URL='[^']*'\\]([^\\[]*)\\[/URL\\]", "$1")
                .replaceAll("\\[/?(B|LIST(=1)?|SIZE(=\\d)?|FONT(=[^\\]]*)?)\\]", "")
                .replace("[*]", ""));
    }

    /** A BBCode page's code spans written as Markdown code, so one pattern reads every page. */
    private static String codeAsBackticks(String text) {
        return text.replaceAll("\\[FONT=[^\\]]*\\](.*?)\\[/FONT\\]", "`$1`");
    }

    private static int count(String text, String part) {
        return text.split(Pattern.quote(part), -1).length - 1;
    }

    private static String words(String text) {
        return text.replaceAll("\\s+", " ").strip();
    }
}
