package io.github.la.pvp.kit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.github.la.pvp.arena.ArenaType;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.Test;

final class PvpKitTest {
    @Test
    void rejectsBlankIds() {
        assertThrows(IllegalArgumentException.class, () -> kit(" ", Map.of(), List.of()));
    }

    @Test
    void normalizesIdAndCopiesDescription() {
        List<String> description = new ArrayList<>(List.of("Original"));
        PvpKit kit = kit("TEST_KIT", Map.of(), description);

        description.set(0, "Changed");

        assertEquals("test_kit", kit.id());
        assertEquals(List.of("Original"), kit.description());
        assertThrows(UnsupportedOperationException.class, () -> kit.description().add("Another"));
    }

    private static PvpKit kit(String id, Map<Integer, ItemStack> items, List<String> description) {
        return new PvpKit(
            id,
            "Test",
            ArenaType.GENERAL,
            Material.STONE,
            items,
            new ItemStack[4],
            null,
            KitRules.standard(),
            List.of(),
            description
        );
    }
}
