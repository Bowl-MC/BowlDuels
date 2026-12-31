package net.bowlmc.duels.loadout;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class KitsTest {
    @Test
    void oldFilesWithoutANameShowTheId() {
        assertThat(Kits.shownName("Only_custom", null)).isEqualTo("Only custom");
        assertThat(Kits.shownName("Only_custom", "&c")).isEqualTo("Only custom");
        assertThat(Kits.shownName("Only_custom", "&cSolo raros")).isEqualTo("&cSolo raros");
    }
}
