package net.bowlmc.duels.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.bowlmc.duels.domain.Movement.State;
import org.junit.jupiter.api.Test;

class DomainTest {
    private static final UUID A = new UUID(0, 1);
    private static final UUID B = new UUID(0, 2);

    @Test
    void readsAmountsAsPlayersWriteThem() {
        assertThat(Amounts.parse("2.500")).hasValue(2500);
        assertThat(Amounts.parse("10k")).hasValue(10_000);
        assertThat(Amounts.parse("1,5m")).hasValue(1_500_000);
        for (String bad : List.of("-5", "1.5", "nada", "", "9999999999999999999", "1e9")) {
            assertThat(Amounts.parse(bad)).as(bad).isEmpty();
        }
    }

    @Test
    void aChallengeExpiresIsReplacedAndIsSpentOnce() {
        Requests<String> r = new Requests<>();
        r.put(A, B, "uno", 100);
        r.put(A, B, "dos", 200);
        assertThat(r.get(A, B, 150)).contains("dos");
        assertThat(r.get(B, A, 150)).isEmpty();
        assertThat(r.get(A, B, 200)).isEmpty();
        assertThat(r.take(A, B, 150)).contains("dos");
        assertThat(r.take(A, B, 150)).isEmpty();
    }

    @Test
    void leavingForgetsChallengesInBothDirections() {
        Requests<String> r = new Requests<>();
        r.put(A, B, "x", 100);
        r.put(B, A, "y", 100);
        r.forget(A);
        assertThat(r.get(A, B, 0)).isEmpty();
        assertThat(r.get(B, A, 0)).isEmpty();
    }

    @Test
    void idsAlwaysGrow() {
        long[] now = {50};
        Ids ids = new Ids(() -> now[0], 100);
        assertThat(ids.next()).isEqualTo(101);
        now[0] = 500;
        assertThat(ids.next()).isEqualTo(500);
        assertThat(ids.next()).isEqualTo(501);
        now[0] = 1;
        assertThat(ids.next()).isEqualTo(502);
    }

    private static Movement move(long amount) {
        return Movement.of(1, 9, A, "Ana", amount);
    }

    @Test
    void anInterruptedChargeCountsOnlyIfTheBalanceWentDown() {
        Movement m = move(-100).trying(500);
        assertThat(m.recover(400).state()).isEqualTo(State.DONE);
        assertThat(m.recover(350).state()).isEqualTo(State.DONE);
        assertThat(m.recover(500).state()).isEqualTo(State.VOID);
        assertThat(m.recover(401).state()).isEqualTo(State.VOID);
        assertThat(move(-100).recover(0).state()).isEqualTo(State.VOID);
    }

    @Test
    void anInterruptedPaymentIsRepeatedOnlyIfItDidNotArrive() {
        Movement m = move(100).trying(500);
        assertThat(m.recover(600).state()).isEqualTo(State.DONE);
        assertThat(m.recover(500).state()).isEqualTo(State.QUEUED);
        // En cola nunca se intento, tenga el saldo que tenga.
        assertThat(move(100).recover(1_000_000).state()).isEqualTo(State.QUEUED);
    }

    @Test
    void whatIsSettledIsNotTouched() {
        assertThat(move(100).with(State.DONE).recover(0).state()).isEqualTo(State.DONE);
        assertThat(move(-100).with(State.VOID).recover(0).state()).isEqualTo(State.VOID);
    }

    @Test
    void aBoxHoldsItsWholeBlocksAndIndexesThem() {
        Box b = Box.of(10, 64, -5, 3, 4, 2);
        assertThat(b.contains(12.99, 67.99, -3.01)).isTrue();
        assertThat(b.contains(13, 65, -4)).isFalse();
        assertThat(b.contains(10, 63.99, -4)).isFalse();
        assertThat(b.below(63.9)).isTrue();
        assertThat(b.volume()).isEqualTo(24);
        for (int i = 0; i < b.volume(); i++) {
            assertThat(b.index(b.dx(i), b.dy(i), b.dz(i))).isEqualTo(i);
        }
    }

    private static final ArenaPlan PLAN = new ArenaPlan(20, 50, 6, 16);

    @Test
    void theArenaLooksTheSameFromBothEnds() {
        for (int y = 0; y < PLAN.sizeY(); y++) {
            for (int z = 0; z < PLAN.sizeZ(); z++) {
                for (int x = 0; x < PLAN.sizeX(); x++) {
                    int ox = PLAN.sizeX() - 1 - x;
                    int oz = PLAN.sizeZ() - 1 - z;
                    assertThat(PLAN.at(x, y, z)).isEqualTo(PLAN.at(ox, y, oz));
                    assertThat(PLAN.noise(x, z, 1)).isEqualTo(PLAN.noise(ox, oz, 1));
                }
            }
        }
    }

    @Test
    void theArenaIsClosedAndHasTheAskedSize() {
        int inside = 0;
        for (int z = 0; z < PLAN.sizeZ(); z++) {
            for (int x = 0; x < PLAN.sizeX(); x++) {
                boolean edge = x == 0 || z == 0 || x == PLAN.sizeX() - 1 || z == PLAN.sizeZ() - 1;
                inside += edge ? 0 : 1;
                for (int y = 0; y < PLAN.sizeY(); y++) {
                    if (edge || y < ArenaPlan.FLOOR_LAYERS || y == PLAN.sizeY() - 1) {
                        assertThat(PLAN.at(x, y, z)).isNotIn(ArenaPlan.Part.AIR, ArenaPlan.Part.PLANT);
                    }
                }
            }
        }
        assertThat(inside).isEqualTo(20 * 50);
    }

    @Test
    void bothStartOnClearGroundAtTheEnds() {
        for (int side = 0; side < 2; side++) {
            int z = (int) PLAN.spawnZ(side);
            for (int x = (int) PLAN.spawnX() - 1; x <= PLAN.spawnX(); x++) {
                assertThat(PLAN.at(x, 1, z)).isEqualTo(ArenaPlan.Part.FLOOR);
                assertThat(PLAN.at(x, 2, z)).isEqualTo(ArenaPlan.Part.AIR);
                assertThat(PLAN.at(x, 3, z)).isEqualTo(ArenaPlan.Part.AIR);
            }
        }
        assertThat(PLAN.spawnZ(1) - PLAN.spawnZ(0)).isEqualTo(43);
    }

    @Test
    void onlyWhatCameFromOutsideIsExtra() {
        Map<String, Integer> before = Map.of("espada", 1, "manzana", 10);
        assertThat(Surplus.extra(before, Map.of("espada", 1, "manzana", 3))).isEmpty();
        assertThat(Surplus.extra(before, Map.of("espada", 2, "llave", 3)))
                .containsExactlyInAnyOrderEntriesOf(Map.of("espada", 1, "llave", 3));
    }

    @Test
    void hidingSomethingAfterConfirmingIsNoticed() {
        Map<String, Integer> confirmed = Map.of("espada", 1, "manzana", 10);
        assertThat(Surplus.missing(confirmed, Map.of("espada", 1, "manzana", 12))).isFalse();
        assertThat(Surplus.missing(confirmed, Map.of("espada", 1, "manzana", 9))).isTrue();
        assertThat(Surplus.missing(confirmed, Map.of("manzana", 10))).isTrue();
    }

    @Test
    void aSnapshotComesBackTheSame() {
        var s = new Snapshot(new byte[] {1, 2, 3}, 4, new Snapshot.Place("mundo", 1.5, 64, -3.25, 90f, -10f),
                new Snapshot.Vitals(7.5, 4, 13, 2.5f, 1f, 30, 0.5f, 1395, 60, 3, 250, 2.5f, "SURVIVAL", true, false,
                        false),
                List.of(new Snapshot.Effect("minecraft:speed", -1, 2, true, false, true)));
        Snapshot back = Snapshot.read(s.write());
        assertThat(back).usingRecursiveComparison().isEqualTo(s);
        assertThat(back.withItems(new byte[0]).vitals()).isEqualTo(s.vitals());
        assertThatThrownBy(() -> Snapshot.read(new byte[] {9})).hasMessageContaining("version");
    }
}
