package net.bowlmc.duels.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import java.util.logging.Logger;
import net.bowlmc.kit.text.Messages;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.junit.jupiter.api.Test;

class KitNamesTest {
    private static String mini(String typed) {
        return MiniMessage.miniMessage().serialize(KitNames.component(typed));
    }

    @Test
    void theIdComesFromWhatIsRead() {
        assertThat(KitNames.id("Clasic Nivel 19")).isEqualTo("clasic_nivel_19");
        assertThat(KitNames.id("&#5B247A&lᴄ&#71318F&lʟᴀꜱɪᴄ &cɴɪᴠᴇʟ 19")).isEqualTo("clasic_nivel_19");
        assertThat(KitNames.id("<gradient:#FF5F6D:#FFC371>Ｏｎｌｙ  Cústom ★</gradient>")).isEqualTo("only_custom");
        assertThat(KitNames.id("ᴀʙᴄᴅᴇꜰɢʜɪᴊᴋʟᴍɴᴏᴘǫʀꜱᴛᴜᴠᴡxʏᴢ")).isEqualTo("abcdefghijklmnopqrstuvwxyz");
        assertThat(KitNames.id("&c★ ✦")).isEmpty();
        assertThat(KitNames.id("a.b/c: d")).isEqualTo("a_b_c_d");
    }

    @Test
    void everyWayOfWritingColorsWorks() {
        Component c = KitNames.component("&cRojo");
        assertThat(c.color()).isEqualTo(NamedTextColor.RED);
        assertThat(KitNames.component("&#5B247AX").color()).isEqualTo(TextColor.color(0x5B247A));
        assertThat(KitNames.component("&x&5&B&2&4&7&AX").color()).isEqualTo(TextColor.color(0x5B247A));
        assertThat(KitNames.component("<#5B247A>X").color()).isEqualTo(TextColor.color(0x5B247A));
        assertThat(mini("&lA&cB")).contains("<bold>A").doesNotContain("<red><bold>").contains("<red>B");
        assertThat(KitNames.plain("&#5B247A&lᴄ&#71318F&lʟ Año & más")).isEqualTo("ᴄʟ Año & más");
        assertThat(mini("<gradient:#FF0000:#0000FF>AB</gradient>")).contains("#ff0000").contains("#0000ff");
    }

    @Test
    void onlyFormatIsAllowed() {
        for (String bad : new String[] {"<click:run_command:'/op yo'>Hola</click>",
            "<hover:show_text:'x'>Hola</hover>",
            "<insert:x>Hola</insert>", "<font:minecraft:alt>Hola</font>", "Ho<newline>la", "<key:key.jump>Hola",
            "<lang:block.minecraft.stone>Hola", "<selector:@a>Hola", "Hola\n"}) {
            Component c = KitNames.component(bad);
            assertThat(KitNames.plain(bad)).as(bad).isEqualTo("Hola");
            assertThat(c.clickEvent()).isNull();
            assertThat(c.hoverEvent()).isNull();
            assertThat(c.insertion()).isNull();
            assertThat(c.font()).isNull();
        }
    }

    /** El que escribio Miguel, con un color por letra. */
    @Test
    void anyLengthIsFine() {
        String typed = "&#5B247A&l\u1d04&#71318F&l\u029f&#8740A4&l\u1d00"
                + "&#9D4FB9&l\ua731&#B35ECE&l\u026a&#C36CDA&l\u1d04 "
                + "&#A85BCB&l\u0274&#9149B7&l\u026a&#7A38A3&l\u1d20&#63278F&l\u1d07&#4C167B&l\u029f &#8A4AB5&l20";
        assertThat(KitNames.blank(typed)).isFalse();
        assertThat(KitNames.plain(typed))
                .isEqualTo("\u1d04\u029f\u1d00\ua731\u026a\u1d04 \u0274\u026a\u1d20\u1d07\u029f 20");
        assertThat(KitNames.id(typed)).isEqualTo("clasic_nivel_20");
        assertThat(mini(typed)).contains("#5b247a").contains("#8a4ab5").contains("bold");
        assertThat(KitNames.id("a".repeat(250))).hasSize(250);
    }

    @Test
    void onlyAnEmptyNameIsRejected() {
        for (String empty : new String[] {"", "   ", "&c&l", "&#5B247A &l", "<red></red>"}) {
            assertThat(KitNames.blank(empty)).as(empty).isTrue();
        }
        assertThat(KitNames.blank("&c.")).isFalse();
        assertThat(KitNames.bare("Clasic Nivel 19")).isTrue();
        assertThat(KitNames.bare("&cClasic")).isFalse();
    }

    /** El nombre va dentro de otros textos: ni pasa a small caps ni les cambia el color. */
    @Test
    void itShowsAsWrittenInsideOtherTexts() {
        String name = "<cmd>" + KitNames.closed("&#5B247A&lClasic Nivel 19") + "</cmd>";
        Messages m = new Messages(Map.of("a", "<gray>Kit <kit> listo", "kit-name.clasic", name),
                Logger.getAnonymousLogger(), Map.of("kit", "kit-name."), true);
        String out = MiniMessage.miniMessage().serialize(m.plain("a", Map.of("kit", "clasic")));
        assertThat(out).contains("Clasic Nivel 19").contains("#5b247a").contains("ʟɪꜱᴛᴏ").doesNotContain("cmd");
        assertThat(out.substring(out.indexOf("19"))).contains("</bold>");
        assertThat(MiniMessage.miniMessage().stripTags(MiniMessage.miniMessage().serialize(
                m.plain("a", Map.of("kit", "Inventario propio"))))).contains("Inventario propio");
    }
}
