package com.neomechanical.neomoderation.moderation;

import com.neomechanical.neomoderation.moderation.MessageTokens.Role;
import com.neomechanical.neomoderation.moderation.MessageTokens.Token;
import com.neomechanical.neomoderation.moderation.MessageTokens.Typing;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The one reading of a message that the word rules ask. */
class MessageTokensTest {

    private static MessageTokens read(String message) {
        return MessageTokens.of(TextNormalizer.normalize(message, true));
    }

    private static List<String> letters(MessageTokens tokens) {
        return tokens.all().stream().map(Token::letters).toList();
    }

    @Test
    void splitsAMessageIntoItsWords() {
        MessageTokens tokens = read("put a torch");
        assertEquals(List.of("put", "a", "torch"), letters(tokens));
        assertEquals(0, tokens.tokenAt(0));
        assertEquals(1, tokens.tokenAt(3));
        assertEquals(2, tokens.tokenAt(8));
    }

    @Test
    void aTokenTypedWithADigitOrSymbolIsTypedAndHasNoPlainLetters() {
        MessageTokens tokens = read("g0 ok b!tch");
        assertEquals(Typing.TYPED, tokens.get(0).typing());
        assertNull(tokens.get(0).plain());
        assertEquals(Typing.PLAIN, tokens.get(1).typing());
        assertEquals("ok", tokens.get(1).plain());
        assertEquals(Typing.TYPED, tokens.get(2).typing());
    }

    @Test
    void anEnglishContractionEndingIsAnEnglishPiece() {
        MessageTokens tokens = read("who're you");
        assertEquals(List.of("who", "re", "you"), letters(tokens));
        assertEquals(Role.ENGLISH_PIECE, tokens.get(1).role());
        assertFalse(tokens.get(1).afterApostrophe());
    }

    @Test
    void aWordAfterAnInWordApostropheIsMarkedButAFrenchElisionIsNot() {
        MessageTokens joined = read("go'ok");
        assertTrue(joined.get(1).afterApostrophe());
        MessageTokens elided = read("pu t'es");
        assertEquals(Role.ELISION, elided.get(1).role());
        assertFalse(elided.get(2).afterApostrophe());
    }

    @Test
    void aReBeforeAHyphenIsAPrefixOnlyBeforeARealWord() {
        assertEquals(Role.ENGLISH_PIECE, read("who re-did it").get(1).role());
        assertEquals(Role.TOKEN, read("who re-x it").get(1).role());
        assertEquals(Role.TOKEN, read("who re-lol it").get(1).role());
    }

    @Test
    void aTypedCharacterRepeatingTheLetterBeforeItStretchesIt() {
        MessageTokens tokens = read("as 5 hole");
        assertTrue(tokens.get(1).stretchesLetter() || tokens.get(1).typing() == Typing.TYPED);
        assertEquals(MessageTokens.STRETCH, tokens.languages(scope(Set.of("as", "hole")))[1]);
    }

    @Test
    void eachTokenCarriesTheLanguagesItIsAnEverydayWordOf() {
        OfflineRuleCompiler.Scope scope = scope(Set.of("put", "a", "torch"));
        MessageTokens tokens = read("put a torch f uck");
        int[] bits = tokens.languages(scope);
        assertEquals(1, bits[0]);
        assertEquals(1, bits[1]);
        assertEquals(1, bits[2]);
        assertEquals(0, bits[3]);
        assertEquals(0, bits[4]);
    }

    @Test
    void theLanguagesAreReadOncePerScope() {
        OfflineRuleCompiler.Scope scope = scope(Set.of("put"));
        MessageTokens tokens = read("put it");
        assertTrue(tokens.languages(scope) == tokens.languages(scope));
    }

    private static OfflineRuleCompiler.Scope scope(Set<String> english) {
        return new OfflineRuleCompiler.Scope(List.of(english), 0, 0);
    }
}
