package com.neomechanical.neomoderation.testing;

import java.util.Map;

/** How wide a line is in Minecraft's chat, in the game's own pixels, with its default font (read from 1.21.11). */
public final class ChatWidth {
    /** The chat box's width until a player changes it in their chat settings. */
    public static final int DEFAULT_CHAT = 320;
    private static final int USUAL = 6;
    /** The letters that are not {@link #USUAL} wide, by their width with the gap after them. */
    private static final Map<Integer, String> OTHERS = Map.of(
            2, "!',.:;i|\u0131",
            3, "`l\u00ed",
            4, " \"()*I[]t{}\u00ee\u0130",
            5, "<>fk\u201c\u201d\u201e",
            7, "@~\u00ab\u00bb");

    private ChatWidth() {
    }

    public static int of(String line) {
        return line.chars().map(ChatWidth::letter).sum();
    }

    private static int letter(int letter) {
        return OTHERS.entrySet().stream()
                .filter(letters -> letters.getValue().indexOf(letter) >= 0)
                .map(Map.Entry::getKey).findFirst().orElse(USUAL);
    }
}
