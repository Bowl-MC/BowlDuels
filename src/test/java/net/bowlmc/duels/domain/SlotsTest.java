package net.bowlmc.duels.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashSet;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class SlotsTest {
    @Test
    void buttonsAreCentered() {
        assertThat(Slots.centered(0, 1, 3)).isEmpty();
        assertThat(Slots.centered(1, 1, 3)).containsExactly(22);
        assertThat(Slots.centered(2, 1, 3)).containsExactly(21, 23);
        assertThat(Slots.centered(3, 1, 3)).containsExactly(21, 22, 23);
        assertThat(Slots.centered(4, 1, 3)).containsExactly(20, 21, 23, 24);
        assertThat(Slots.centered(8, 1, 3)).hasSize(8).startsWith(11);
    }

    @Test
    void anyCountFitsWithoutRepeatingAndIsSymmetric() {
        for (int n = 1; n <= 30; n++) {
            List<Integer> slots = Slots.centered(n, 1, 3);
            assertThat(slots).hasSize(Math.min(n, 21)).doesNotHaveDuplicates()
                    .allMatch(s -> s >= 9 && s < 36 && s % 9 >= 1 && s % 9 <= 7);
            assertThat(slots.stream().map(s -> s / 9 * 9 + 8 - s % 9).toList())
                    .containsExactlyInAnyOrderElementsOf(new HashSet<>(slots));
        }
    }

    @Test
    void pages() {
        List<Integer> all = IntStream.range(0, 45).boxed().toList();
        assertThat(Slots.pages(0, 21)).isEqualTo(1);
        assertThat(Slots.pages(21, 21)).isEqualTo(1);
        assertThat(Slots.pages(45, 21)).isEqualTo(3);
        assertThat(Slots.page(all, 0, 21)).hasSize(21).startsWith(0);
        assertThat(Slots.page(all, 2, 21)).containsExactly(42, 43, 44);
        // La gente se va con el menu abierto: la pagina que ya no existe es la ultima.
        assertThat(Slots.page(all, 9, 21)).containsExactly(42, 43, 44);
        assertThat(Slots.page(List.of(), 1, 21)).isEmpty();
    }

    @Test
    void pendingRequestsAreListedInOrder() {
        Requests<String> r = new Requests<>();
        UUID me = UUID.randomUUID();
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        r.put(b, me, "b", 200);
        r.put(a, me, "a", 100);
        r.put(me, a, "mio", 300);
        assertThat(r.to(me, 50)).containsExactly(a, b);
        assertThat(r.to(me, 100)).containsExactly(b);
        assertThat(r.to(b, 50)).isEmpty();
    }

    @Test
    void halfTypedCommandsAreUnderstoodOnlyIfHarmless() {
        List<String> player = List.of("retar", "aceptar", "rechazar", "premios", "rendirse", "ayuda");
        assertThat(Shortcuts.guess("prem", player)).isEqualTo("premios");
        assertThat(Shortcuts.guess("PREMIO", player)).isEqualTo("premios");
        assertThat(Shortcuts.guess("recoger", player)).isEqualTo("premios");
        assertThat(Shortcuts.guess("ayu", player)).isEqualTo("ayuda");
        for (String no : List.of("", "a", "re", "rend", "acep", "Beto", "premiosx")) {
            assertThat(Shortcuts.guess(no, player)).as(no).isNull();
        }
    }
}
