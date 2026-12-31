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
import net.bowlmc.kit.data.Migrations;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DuelStoreTest {
    private static final UUID A = new UUID(0, 1);
    private static final UUID B = new UUID(0, 2);
    private static final byte[] PRE_A = {1};
    private static final byte[] PRE_B = {2};

    /** Lo que apuestan: Ana dos cosas y Beto una. */
    private static final Prize SWORD = new Prize(13, 10, A, new byte[] {51});
    private static final Prize APPLES = new Prize(14, 10, A, new byte[] {52});
    private static final Prize BLOCKS = new Prize(15, 10, B, new byte[] {53});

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
        store.create(new DuelRow(10, A, "Ana", B, "Beto", null, 50, 50), List.of(charge(11, A), charge(12, B)));
        store.begin(10, "nieve1", Map.of(A, PRE_A, B, PRE_B), List.of(SWORD, APPLES, BLOCKS));
    }

    private static Outcome outcome(UUID winner, Map<UUID, byte[]> results, List<Prize> prizes,
            List<Movement> payments, boolean untouched) {
        return new Outcome(10, winner, "x", results, prizes, payments, untouched);
    }

    @Test
    void aDuelCutHalfwayIsFoundWithItsCoinsAndStates() {
        started();
        Unfinished u = store.unfinished();
        assertThat(u.duels()).containsExactly(10L);
        assertThat(u.movements()).containsExactly(charge(11, A), charge(12, B));
        assertThat(u.states()).containsOnly(Map.entry(A, 10L), Map.entry(B, 10L));
        assertThat(u.lastId()).isEqualTo(15);
        assertThat(store.state(10, A)).isEqualTo(PRE_A);
    }

    @Test
    void theResultReplacesTheStateFromBefore() {
        started();
        store.finish(outcome(A, Map.of(A, new byte[] {7}), List.of(new Prize(20, 10, A, new byte[] {5})),
                List.of(Movement.of(21, 10, A, "Ana", 100)), false));
        assertThat(store.state(10, A)).containsExactly(7);
        assertThat(store.state(10, B)).isEqualTo(PRE_B);
        assertThat(store.prizes(A)).extracting(Prize::id).containsExactly(13L, 14L, 15L, 20L);
        Unfinished u = store.unfinished();
        assertThat(u.duels()).isEmpty();
        assertThat(u.movements()).filteredOn(m -> m.state() == State.QUEUED).extracting(Movement::amount)
                .containsExactly(100L);
        assertThat(u.states()).containsKeys(A, B);
    }

    @Test
    void winsAndLossesComeFromTheHistory() {
        assertThat(store.score(A)).isEqualTo(new Score(0, 0));
        started();
        assertThat(store.score(A)).isEqualTo(new Score(0, 0));
        store.finish(outcome(A, Map.of(), List.of(), List.of(), false));
        store.create(new DuelRow(50, B, "Beto", A, "Ana", "clasic", 0, 0), List.of());
        store.finish(new Outcome(50, null, "limit", Map.of(), List.of(), List.of(), false));
        assertThat(store.score(A)).isEqualTo(new Score(1, 0));
        assertThat(store.score(B)).isEqualTo(new Score(0, 1));
    }

    @Test
    void finishingAgainDoesNotRepeatThePrizes() {
        started();
        store.finish(outcome(A, Map.of(), List.of(new Prize(20, 10, A, new byte[] {5})), List.of(), false));
        store.finish(outcome(A, Map.of(), List.of(new Prize(21, 10, A, new byte[] {6})), List.of(), false));
        assertThat(store.prizes(A)).extracting(Prize::id).containsExactly(13L, 14L, 15L, 21L);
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
        // Lo apostado nunca salio de su inventario: darselo seria duplicarlo.
        assertThat(store.prizes(A)).isEmpty();
        assertThat(store.prizes(B)).isEmpty();
        assertThat(store.returnStakes()).isZero();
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
    void theWinnerGetsBothStakesOnce() {
        started();
        assertThat(store.finish(outcome(B, Map.of(), List.of(), List.of(), false))).extracting(Prize::player)
                .containsOnly(B).hasSize(3);
        assertThat(store.prizes(A)).isEmpty();
        assertThat(store.prizes(B)).extracting(Prize::item).containsExactly(SWORD.item(), APPLES.item(),
                BLOCKS.item());
        assertThat(store.returnStakes()).isZero();
        store.removePrizes(List.of(13L, 14L, 15L));
        assertThat(store.returnStakes()).isZero();
        assertThat(store.prizes(B)).isEmpty();
    }

    @Test
    void withoutWinnerEachOneGetsTheirOwnStake() {
        started();
        store.finish(outcome(null, Map.of(), List.of(), List.of(), false));
        assertThat(store.prizes(A)).extracting(Prize::id).containsExactly(13L, 14L);
        assertThat(store.prizes(B)).extracting(Prize::id).containsExactly(15L);
    }

    @Test
    void theStakesOfADuelCutHalfwayGoBackToTheirOwnersOnce() {
        started();
        assertThat(store.returnStakes()).isEqualTo(3);
        assertThat(store.returnStakes()).isZero();
        store.recover(List.of(10L), List.of());
        assertThat(store.prizes(A)).extracting(Prize::id).containsExactly(13L, 14L);
        assertThat(store.prizes(B)).extracting(Prize::id).containsExactly(15L);
        assertThat(store.state(10, A)).isEqualTo(PRE_A);
    }

    @Test
    void savingTheStartAgainDoesNotRepeatTheStakes() {
        started();
        store.begin(10, "nieve1", Map.of(A, new byte[] {9}, B, PRE_B), List.of(SWORD, APPLES, BLOCKS));
        assertThat(store.state(10, A)).containsExactly(9);
        assertThat(store.returnStakes()).isEqualTo(3);
    }

    /** Un fallo a mitad no deja lo apostado en dos sitios ni en ninguno. */
    @Test
    void aFailedEndKeepsTheStakesHeld() {
        started();
        Prize same = new Prize(13, 10, A, new byte[] {5});
        assertThatThrownBy(() -> store.finish(outcome(B, Map.of(), List.of(same), List.of(), false)))
                .isInstanceOf(IllegalStateException.class);
        assertThat(store.prizes(B)).isEmpty();
        assertThat(store.returnStakes()).isEqualTo(3);
    }

    @Test
    void oldStakesArePurgedOnlyOnceGiven() throws Exception {
        started();
        long later = System.currentTimeMillis() + 1000;
        store.purge(later);
        assertThat(count("stakes")).isEqualTo(3);
        store.finish(outcome(A, Map.of(), List.of(), List.of(), false));
        store.purge(later);
        assertThat(count("stakes")).isZero();
        assertThat(store.prizes(A)).hasSize(3);
    }

    private int count(String table) throws Exception {
        try (var s = db.connection().createStatement(); var rs = s.executeQuery("SELECT COUNT(*) FROM " + table)) {
            return rs.getInt(1);
        }
    }

    /** La base de la version anterior, con un duelo cortado, coins retenidas y un premio sin recoger. */
    @Test
    void aDatabaseFromTheFirstVersionKeepsEverything() throws Exception {
        try (Database old = Database.sqlite(dir.resolve("vieja.db"))) {
            old.migrate(new Migrations("db", "bowlduels", 1));
            try (var s = old.connection().createStatement()) {
                s.execute("INSERT INTO duels(id, a, a_name, b, b_name, kit, bet, status) VALUES(10, '" + A
                        + "', 'Ana', '" + B + "', 'Beto', NULL, 50, 'OPEN')");
                s.execute("INSERT INTO states(duel, player, pre) VALUES(10, '" + A + "', x'01')");
                s.execute("INSERT INTO movements VALUES(11, 10, '" + A + "', 'x', -50, 200, 'DONE')");
                s.execute("INSERT INTO prizes VALUES(12, 9, '" + B + "', x'07')");
            }
            DuelStore migrated = new DuelStore(old);
            Unfinished u = migrated.unfinished();
            assertThat(u.duels()).containsExactly(10L);
            assertThat(u.movements()).containsExactly(charge(11, A).with(State.DONE));
            assertThat(u.states()).containsOnly(Map.entry(A, 10L));
            assertThat(u.lastId()).isEqualTo(12);
            assertThat(migrated.state(10, A)).isEqualTo(PRE_A);
            assertThat(migrated.prizes(B)).extracting(Prize::id).containsExactly(12L);
            assertThat(migrated.returnStakes()).isZero();
            // Abrirla otra vez no cambia nada.
            assertThat(new DuelStore(old).unfinished()).isEqualTo(u);
        }
    }
}
