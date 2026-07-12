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
        if (this.colors.size() == 1) {
            return Component.text(text, this.colors.getFirst());
        }
        for (int index = 0; index < text.length(); index++) {
            double characterProgress = text.length() <= 1 ? 0.0D : (double) index / (double) (text.length() - 1);
            double progress = (characterProgress + (double) frame * 0.025D) % 1.0D;
            result = result.append(Component.text(String.valueOf(text.charAt(index)), interpolatedColor(progress)));
        }
        return result;
    }

    private TextColor interpolatedColor(double progress) {
        double scaled = progress * this.colors.size();
        int firstIndex = (int) Math.floor(scaled) % this.colors.size();
        int secondIndex = (firstIndex + 1) % this.colors.size();
        double fraction = scaled - Math.floor(scaled);
        TextColor first = this.colors.get(firstIndex);
        TextColor second = this.colors.get(secondIndex);
        return TextColor.color(
            interpolate(first.red(), second.red(), fraction),
            interpolate(first.green(), second.green(), fraction),
            interpolate(first.blue(), second.blue(), fraction)
        );
    }

    private static int interpolate(int first, int second, double fraction) {
        return (int) Math.round(first + (second - first) * fraction);
    }
}
