package com.omni.client;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Short-text rule (owner, dev12): ordinary hover text is
 * basic words only - at most 2 lines, a few words each,
 * numbers kept. Anything longer lives behind a "?" help
 * icon, whose hover wraps the detail to short lines.
 * No wall-of-text hover anywhere. CLIENT ONLY.
 */
final class HelpTip {
    private HelpTip() {}

    /** "?" icon size, same everywhere. */
    static final int ICON = 11;
    /** Max words on one "?" detail line. */
    private static final int DETAIL_WORDS = 7;
    /** Max words in a one-line short description. */
    private static final int SHORT_WORDS = 8;
    private static final Set<String> TRAILING = Set.of(
            "and", "or", "to", "the", "a", "an", "for",
            "with", "of", "in", "on", "-", "+", "·", "/",
            "you", "your", "they", "them", "it", "its",
            "this", "that", "while", "when", "if", "then",
            "so", "but", "as", "at", "by", "from", "into",
            "no", "near", "is", "are", "be");

    /** Ordinary hover: first 2 non-empty lines only. */
    static List<Component> lines(String... lines) {
        List<Component> out = new ArrayList<>();
        for (String line : lines) {
            if (line == null || line.isBlank()) continue;
            out.add(Component.literal(line));
            if (out.size() == 2) break;
        }
        return out;
    }

    /** "?" detail: every text wrapped to short lines. */
    static List<Component> detail(String... texts) {
        List<Component> out = new ArrayList<>();
        for (String text : texts) {
            if (text == null || text.isBlank()) continue;
            for (String line : wrap(text)) {
                out.add(Component.literal(line));
            }
        }
        return out;
    }

    /** "?" detail from pre-built lines, re-wrapped short. */
    static List<Component> detailLines(List<Component> lines) {
        List<Component> out = new ArrayList<>();
        for (Component line : lines) {
            for (String wrapped : wrap(line.getString())) {
                out.add(Component.literal(wrapped));
            }
        }
        return out;
    }

    /** Wrap one text to lines of at most 7 words. */
    static List<String> wrap(String text) {
        List<String> out = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        int words = 0;
        for (String word : text.trim().split("\\s+")) {
            if (word.isEmpty()) continue;
            if (words == DETAIL_WORDS) {
                out.add(line.toString());
                line.setLength(0);
                words = 0;
            }
            if (words > 0) line.append(' ');
            line.append(word);
            words++;
        }
        if (words > 0) out.add(line.toString());
        return out;
    }

    /**
     * Few-words version of a description for ordinary
     * hover / row labels: drops the trailing "(item
     * feature.)" note, keeps the first sentence, caps at
     * 8 words (full text stays behind "?").
     */
    static String shortText(String text) {
        if (text == null) return "";
        String s = text.trim();
        int paren = s.lastIndexOf(" (");
        if (paren > 0 && s.endsWith(")")) {
            s = s.substring(0, paren).trim();
        }
        int sentence = s.indexOf(". ");
        if (sentence > 0) s = s.substring(0, sentence + 1);
        String[] words = s.split("\\s+");
        if (words.length <= SHORT_WORDS) return s;
        int end = SHORT_WORDS;
        while (end > 3 && TRAILING.contains(
                words[end - 1].toLowerCase()
                        .replaceAll("[,;:]$", ""))) {
            end--;
        }
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < end; i++) {
            if (i > 0) out.append(' ');
            out.append(words[i]);
        }
        return out.toString().replaceAll("[,;:]$", "") + "…";
    }

    static boolean inside(int mouseX, int mouseY, int x, int y) {
        return mouseX >= x && mouseX < x + ICON
                && mouseY >= y && mouseY < y + ICON;
    }

    /** Draw the "?" icon; returns true while hovered. */
    static boolean drawIcon(GuiGraphics g, Font font,
                            int x, int y, int mouseX, int mouseY,
                            int accent, int muted) {
        boolean hov = inside(mouseX, mouseY, x, y);
        g.fill(x, y, x + ICON, y + ICON, 0xFF1A1A26);
        int edge = hov ? accent : muted;
        g.fill(x, y, x + ICON, y + 1, edge);
        g.fill(x, y + ICON - 1, x + ICON, y + ICON, edge);
        g.fill(x, y, x + 1, y + ICON, edge);
        g.fill(x + ICON - 1, y, x + ICON, y + ICON, edge);
        g.drawCenteredString(font, "?", x + ICON / 2 + 1,
                y + 2, hov ? accent : 0xFFC6C6DA);
        return hov;
    }
}
