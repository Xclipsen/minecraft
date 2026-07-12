package io.github.la.challenge.timer;

import java.util.ArrayList;
import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.configuration.file.FileConfiguration;

public final class TimerStyle {
    private static final List<TextColor> DEFAULT_BLUE = List.of(
        TextColor.color(0x38BDF8),
        TextColor.color(0x3B82F6),
        TextColor.color(0x60A5FA),
        TextColor.color(0x93C5FD)
    );

    private final List<TextColor> colors;

    private TimerStyle(List<TextColor> colors) {
        this.colors = colors.isEmpty() ? DEFAULT_BLUE : List.copyOf(colors);
    }

    public static TimerStyle fromConfig(FileConfiguration config) {
        String styleName = config.getString("timer.display.style", "blue");
        List<String> rawColors = config.getStringList("timer.display.styles." + styleName + ".colors");
        List<TextColor> colors = new ArrayList<>();
        for (String rawColor : rawColors) {
            TextColor color = TextColor.fromHexString(rawColor);
            if (color != null) {
                colors.add(color);
            }
        }
        return new TimerStyle(colors);
    }

    public Component render(String text, long frame) {
        Component result = Component.empty();
        for (int index = 0; index < text.length(); index++) {
            int colorIndex = Math.floorMod(index + (int) frame, this.colors.size());
            result = result.append(Component.text(String.valueOf(text.charAt(index)), this.colors.get(colorIndex)));
        }
        return result;
    }
}
