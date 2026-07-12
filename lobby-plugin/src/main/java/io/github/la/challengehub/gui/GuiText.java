package io.github.la.challengehub.gui;

import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;

final class GuiText {
    private GuiText() {
    }

    static Component title(String text, NamedTextColor color) {
        return Component.text(text, color).decoration(TextDecoration.ITALIC, false);
    }

    static Component blank() {
        return Component.text(" ").decoration(TextDecoration.ITALIC, false);
    }

    static List<Component> lore(List<String> lines) {
        return lines.stream().map(GuiText::loreLine).toList();
    }

    private static Component loreLine(String line) {
        if (line == null || line.isBlank()) {
            return Component.empty().decoration(TextDecoration.ITALIC, false);
        }
        return Component.text(line, loreColor(line)).decoration(TextDecoration.ITALIC, false);
    }

    private static NamedTextColor loreColor(String line) {
        if (line.startsWith("Warning:") || line.startsWith("Effect: Deletes") || line.startsWith("This cannot")) {
            return NamedTextColor.RED;
        }
        if (line.startsWith("Left-click:") || line.startsWith("Right-click:") || line.startsWith("Shift-right-click:")
            || line.startsWith("Action:")) {
            return NamedTextColor.YELLOW;
        }
        if (line.startsWith("Status:") || line.startsWith("Current:") || line.startsWith("Selected:")
            || line.startsWith("Mode:") || line.startsWith("Reset:")
            || line.startsWith("Name:") || line.startsWith("Difficulty:") || line.startsWith("Challenges:")
            || line.startsWith("Seed:") || line.startsWith("Criteria:") || line.startsWith("Timeout:")
            || line.startsWith("Port:") || line.startsWith("ID:")) {
            return NamedTextColor.WHITE;
        }
        return NamedTextColor.GRAY;
    }
}
