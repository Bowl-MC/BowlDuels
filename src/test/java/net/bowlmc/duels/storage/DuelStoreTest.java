package net.bowlmc.duels.storage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.bowlmc.duels.domain.Movement;
import net.bowlmc.duels.domain.Movement.State;
import net.bowlmc.kit.data.Database;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DuelStoreTest {
    private static final UUID A = new UUID(0, 1);
    private static final UUID B = new UUID(0, 2);
    private static final byte[] PRE_A = {1};
    private static final byte[] PRE_B = {2};

    @TempDir
    Path dir;
    private Database db;
    private DuelStore store;

    @BeforeEach
    void open() {
        db = Database.sqlite(dir.resolve("duels.db"));
        store = new DuelStore(db);
    }

    @AfterEach
    void close() {
        db.close();
    }

    private static Movement charge(long id, UUID who) {
        return Movement.of(id, 10, who, "x", -50).trying(200);
    }

    private void started() {
        store.create(new DuelRow(10, A, "Ana", B, "Beto", null, 50), List.of(charge(11, A), charge(12, B)));
        store.begin(10, "nieve1", Map.of(A, PRE_A, B, PRE_B));
    }

    private static Outcome outcome(UUID winner, Map<UUID, byte[]> results, List<Prize> prizes,
            List<Movement> payments, boolean untouched) {
        return new Outcome(10, winner, "x", results, prizes, payments, untouched);
    }

    @Test
    void aDuelCutHalfwayIsFoundWithItsCoinsStatesAndArena() {
        started();
        Unfinished u = store.unfinished();
        assertThat(u.duels()).containsExactly(10L);
        assertThat(u.movements()).containsExactly(charge(11, A), charge(12, B));
        assertThat(u.states()).containsOnly(Map.entry(A, 10L), Map.entry(B, 10L));
        assertThat(u.dirtyArenas()).containsExactly("nieve1");
        assertThat(u.lastId()).isEqualTo(12);
        assertThat(store.state(10, A)).isEqualTo(PRE_A);
    }

    @Test
    void theResultReplacesTheStateFromBefore() {
        started();
        store.finish(outcome(A, Map.of(A, new byte[] {7}), List.of(new Prize(20, 10, A, new byte[] {5})),
                List.of(Movement.of(21, 10, A, "Ana", 100)), false));
        assertThat(store.state(10, A)).containsExactly(7);
        assertThat(store.state(10, B)).isEqualTo(PRE_B);
        assertThat(store.prizes(A)).extracting(Prize::id).containsExactly(20L);
        Unfinished u = store.unfinished();
        assertThat(u.duels()).isEmpty();
        assertThat(u.movements()).filteredOn(m -> m.state() == State.QUEUED).extracting(Movement::amount)
                .containsExactly(100L);
        assertThat(u.states()).containsKeys(A, B);
    }

    @Test
    void finishingAgainDoesNotRepeatThePrizes() {
        started();
        store.finish(outcome(A, Map.of(), List.of(new Prize(20, 10, A, new byte[] {5})), List.of(), false));
        store.finish(outcome(A, Map.of(), List.of(new Prize(21, 10, A, new byte[] {6})), List.of(), false));
        assertThat(store.prizes(A)).extracting(Prize::id).containsExactly(21L);
    }

    @Test
    void ifSomethingFailsNothingIsSaved() {
        started();
        Prize same = new Prize(20, 10, A, new byte[] {5});
        assertThatThrownBy(() -> store.finish(outcome(A, Map.of(A, new byte[] {7}), List.of(same, same),
                List.of(Movement.of(21, 10, A, "Ana", 100)), false))).isInstanceOf(IllegalStateException.class);
        assertThat(store.unfinished().duels()).containsExactly(10L);
        assertThat(store.state(10, A)).isEqualTo(PRE_A);
        assertThat(store.prizes(A)).isEmpty();
        assertThat(store.unfinished().movements()).hasSize(2);
    }

    @Test
    void aDuelLeftBeforeTouchingAnyoneHasNothingToReturn() {
        started();
        store.finish(outcome(null, Map.of(), List.of(), List.of(), true));
        assertThat(store.unfinished().states()).isEmpty();
    }

    @Test
    void settlingCoversOlderDuelsAndOnlyThatPlayer() {
        started();
        store.settled(A, 15);
        assertThat(store.unfinished().states()).containsOnlyKeys(B);
    }

    @Test
    void recoveringCancelsTheDuelAndQueuesTheRefundsTogether() {
        started();
        store.recover(List.of(10L), List.of(charge(11, A).with(State.DONE), charge(12, B).with(State.VOID),
                Movement.of(30, 10, A, "Ana", 50)));
        Unfinished u = store.unfinished();
        assertThat(u.duels()).isEmpty();
        assertThat(u.movements()).extracting(Movement::id).containsExactly(30L);
        // Lo que tenian antes sigue esperando a que entren.
        assertThat(store.state(10, B)).isEqualTo(PRE_B);
    }

    @Test
    void prizesFromOutsideSurviveTheEndOfTheDuel() {
        started();
        store.addPrizes(List.of(new Prize(40, 0, B, new byte[] {1}), new Prize(41, 0, B, new byte[] {2})));
        store.finish(outcome(A, Map.of(), List.of(), List.of(), false));
        store.removePrizes(List.of(40L));
        assertThat(store.prizes(B)).extracting(Prize::id).containsExactly(41L);
    }

    @Test
    void onlyReturnedStatesArePurged() {
        started();
        store.finish(outcome(A, Map.of(), List.of(), List.of(), false));
        store.settled(A, 10);
        store.purge(System.currentTimeMillis() + 1000);
        assertThat(store.state(10, A)).isNull();
        assertThat(store.state(10, B)).isEqualTo(PRE_B);
    }

    @Test
    void aCleanArenaIsForgotten() {
        started();
        store.clean("nieve1");
        assertThat(store.unfinished().dirtyArenas()).isEmpty();
    }
}
