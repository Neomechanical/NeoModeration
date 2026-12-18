package com.neomechanical.neomoderation.moderation;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * One reading of a message that every word rule asks.
 *
 * <p>{@link TextNormalizer} folds a message to letters and digits and records where tokens begin and end. This reads
 * that once into tokens, each with how it was typed ({@link Typing}), how it joins the token before it, and, for a
 * rule's {@link OfflineRuleCompiler.Scope}, the languages it could be an everyday word of. The allowed phrases, the
 * language test and the everyday-word rules ask these tokens instead of each walking the characters again, so a
 * change to how a message is read is made here once.</p>
 *
 * <p>The reading is made on the first question, not when the object is built: most chat is clean, and a clean message
 * that holds no word of an allowed phrase and no candidate banned word is never asked anything.</p>
 */
final class MessageTokens {

    /** {@link #languages} of a token that only stretches the letter before it. */
    static final int STRETCH = -1;
    /** The bit of English, which {@link OfflineRuleCompiler.Scope} always lists first. */
    static final int ENGLISH = 1;
    /** French elided words, which an apostrophe joins to the next word: l', d', j', t', s', m', n', c', qu'. */
    private static final Set<String> ELISIONS = Set.of("l", "d", "j", "t", "s", "m", "n", "c", "qu");
    /** Fewer letters than this follow "re-" as a word of its own. */
    private static final int PREFIXED_WORD_LETTERS = 3;
    /** Chat noises, which follow "re-" in nothing anyone writes as two words. */
    private static final Set<String> INTERJECTIONS = Set.of(
            "lol", "lmao", "lmfao", "rofl", "omg", "xd", "xdd", "haha", "idk", "brb", "afk", "irl", "ngl", "tbh",
            "wtf", "bruh", "kek");

    /** How a token was typed. */
    enum Typing {
        /** Every character was written as the letter or number it reads as. */
        PLAIN,
        /** At least one character is a digit or symbol read as a letter ("g0", "b!tch"). */
        TYPED
    }

    /**
     * What a token is, before any language is asked.
     */
    enum Role {
        /** The end of an English contraction ("who're"), or the "re" of "re-did": English whatever the packs say. */
        ENGLISH_PIECE,
        /** A French elision before an apostrophe ("t" in "t'es"). */
        ELISION,
        /** An ordinary token: a word, a number or a typed spelling. */
        TOKEN
    }

    /**
     * A token of the message.
     *
     * @param start            first normalised character
     * @param end              one past the last normalised character
     * @param letters          its characters as the normalised text holds them
     * @param typing           how it was typed
     * @param afterApostrophe  whether it follows an apostrophe or joiner inside a word that is no English
     *                         contraction and no French elision ("f'uck", "put_a")
     * @param role             what it is
     * @param stretchesLetter  whether it is one typed character repeating the letter before it
     * @param startsNumber     whether it is a lone digit read as the last letter of the piece before it
     *                         ("shi 7"): a match may end at it, never start there, and it may be a number
     */
    record Token(int start, int end, String letters, Typing typing, boolean afterApostrophe, Role role,
                 boolean stretchesLetter, boolean startsNumber) {

        /** The letters when every character was written as itself, else {@code null}. */
        String plain() {
            return typing == Typing.PLAIN ? letters : null;
        }
    }

    private final TextNormalizer.Normalized text;
    /** Null until the first question: see {@link #read()}. */
    private List<Token> tokens;
    private int[] tokenAt;
    private OfflineRuleCompiler.Scope readScope;
    private int[] readLanguages;

    private MessageTokens(TextNormalizer.Normalized text) {
        this.text = text;
    }

    /** The tokens of a normalised message, read on the first question. */
    static MessageTokens of(TextNormalizer.Normalized text) {
        return new MessageTokens(text);
    }

    /** Reads the message into tokens once. One message is checked on one thread, like {@link #languages}. */
    private List<Token> read() {
        if (tokens != null) {
            return tokens;
        }
        List<int[]> spans = new ArrayList<>();
        boolean[] tokenStart = text.tokenStart();
        boolean[] tokenEnd = text.tokenEnd();
        int begin = -1;
        for (int i = 0; i < text.length(); i++) {
            if (tokenStart[i]) {
                begin = i;
            }
            if (tokenEnd[i] && begin >= 0) {
                spans.add(new int[]{begin, i + 1});
                begin = -1;
            }
        }
        int[] at = new int[text.length()];
        String[] letters = new String[spans.size()];
        Typing[] typing = new Typing[spans.size()];
        for (int t = 0; t < spans.size(); t++) {
            int[] span = spans.get(t);
            letters[t] = new String(text.chars(), span[0], span[1] - span[0]);
            typing[t] = typingOf(text, span);
            for (int i = span[0]; i < span[1]; i++) {
                at[i] = t;
            }
        }
        List<Token> built = new ArrayList<>(spans.size());
        for (int t = 0; t < spans.size(); t++) {
            int[] span = spans.get(t);
            String before = t > 0 && typing[t - 1] == Typing.PLAIN ? letters[t - 1] : null;
            boolean afterApostrophe = text.apostrophe()[span[0]] && !text.joinBlocked()[span[0]]
                    && !(before != null && ELISIONS.contains(before));
            boolean prefixed = text.prefix()[span[0]] && t + 1 < spans.size()
                    && prefixesAWord(typing[t + 1] == Typing.PLAIN ? letters[t + 1] : null);
            Role role = Role.TOKEN;
            if (text.joinBlocked()[span[0]] || prefixed) {
                role = Role.ENGLISH_PIECE;
            } else if (typing[t] == Typing.PLAIN && ELISIONS.contains(letters[t]) && t + 1 < spans.size()
                    && text.apostrophe()[spans.get(t + 1)[0]]) {
                role = Role.ELISION;
            }
            boolean stretches = span[1] - span[0] == 1 && span[0] > 0
                    && text.chars()[span[0]] == text.chars()[span[0] - 1];
            built.add(new Token(span[0], span[1], letters[t], typing[t], afterApostrophe, role, stretches,
                    text.noStart()[span[0]]));
        }
        tokenAt = at;
        tokens = List.copyOf(built);
        return tokens;
    }

    private static Typing typingOf(TextNormalizer.Normalized text, int[] span) {
        for (int i = span[0]; i < span[1]; i++) {
            if (text.leet()[i]) {
                return Typing.TYPED;
            }
        }
        return Typing.PLAIN;
    }

    /** Whether the word after a "re-" is a word of its own ("re-did", "re-joined"), not "re-x" or "re-lol". */
    private static boolean prefixesAWord(String next) {
        return next != null && next.length() >= PREFIXED_WORD_LETTERS && !INTERJECTIONS.contains(next);
    }

    /** The normalised text these tokens read. */
    TextNormalizer.Normalized text() {
        return text;
    }

    List<Token> all() {
        return read();
    }

    int size() {
        return read().size();
    }

    Token get(int index) {
        return read().get(index);
    }

    /** Index of the token holding normalised character {@code charIndex}. */
    int tokenAt(int charIndex) {
        read();
        return tokenAt[charIndex];
    }

    /**
     * Whether a match from {@code start} to {@code end} runs across a space. A match starts at a token's start and
     * ends at a token's end, so it does when its first and last characters sit in different tokens.
     */
    boolean crossesSpace(int start, int end) {
        if (end <= start + 1) {
            return false;
        }
        read();
        return tokenAt[start] != tokenAt[end - 1];
    }

    /**
     * Per token, a bit for each language of {@code scope} it is an everyday word of, {@link #STRETCH} for a token
     * that only repeats the letter before it, and for an English piece or a French elision the bits that read it.
     * Computed once for the scope a message is read in.
     */
    int[] languages(OfflineRuleCompiler.Scope scope) {
        if (readLanguages != null && readScope == scope) {
            return readLanguages;
        }
        List<Token> tokens = read();
        List<Set<String>> languages = scope.languages();
        int[] bits = new int[tokens.size()];
        for (int t = 0; t < bits.length; t++) {
            Token token = tokens.get(t);
            if (token.role() == Role.ENGLISH_PIECE) {
                bits[t] = ENGLISH;
            } else if (token.role() == Role.ELISION) {
                bits[t] = scope.elides();  // "t'" in "pu, t'es": a French word
            } else if (token.plain() == null) {
                if (token.stretchesLetter()) {
                    bits[t] = STRETCH;
                }
            } else {
                for (int language = 0; language < languages.size(); language++) {
                    if (languages.get(language).contains(token.plain())) {
                        bits[t] |= 1 << language;
                    }
                }
            }
        }
        readScope = scope;
        readLanguages = bits;
        return bits;
    }
}
