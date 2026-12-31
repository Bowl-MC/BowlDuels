package net.bowlmc.duels.storage;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.bowlmc.duels.domain.Movement;
import net.bowlmc.kit.data.Database;
import net.bowlmc.kit.data.Migrations;

/** La base de datos. Todo bloquea: se llama desde el hilo de datos, menos {@link #unfinished} al arrancar. */
public final class DuelStore {
    public static final Migrations MIGRATIONS = new Migrations("db", "bowlduels", 2);

    private interface Work {
        void run(Connection c) throws SQLException;
    }

    private final Database db;

    public DuelStore(Database db) {
        this.db = db;
        db.migrate(MIGRATIONS);
    }

    private void transaction(Work work) {
        try {
            Connection c = db.connection();
            c.setAutoCommit(false);
            try {
                work.run(c);
                c.commit();
            } catch (SQLException | RuntimeException e) {
                c.rollback();
                throw e;
            } finally {
                c.setAutoCommit(true);
            }
        } catch (SQLException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void update(Connection c, String sql, Object... args) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            for (int i = 0; i < args.length; i++) {
                ps.setObject(i + 1, args[i] instanceof UUID u ? u.toString() : args[i]);
            }
            ps.executeUpdate();
        }
    }

    // duelos

    public void create(DuelRow d, Collection<Movement> charges) {
        transaction(c -> {
            update(c, "INSERT INTO duels(id, a, a_name, b, b_name, kit, bet, bet_b, status)"
                    + " VALUES(?,?,?,?,?,?,?,?,'OPEN')",
                    d.id(), d.a(), d.aName(), d.b(), d.bName(), d.kit(), d.betA(), d.betB());
            for (Movement m : charges) {
                put(c, m);
            }
        });
    }

    /**
     * Guarda como estaban los dos antes de tocarlos y lo que apuestan, todo a la vez: {@code pre} ya no lleva los
     * objetos de {@code stakes}. Se puede repetir: vale lo ultimo.
     */
    public void begin(long duel, String arena, Map<UUID, byte[]> pre, Collection<Prize> stakes) {
        transaction(c -> {
            update(c, "UPDATE duels SET arena=? WHERE id=?", arena, duel);
            for (var e : pre.entrySet()) {
                update(c, "INSERT OR REPLACE INTO states(duel, player, pre) VALUES(?,?,?)", duel, e.getKey(),
                        e.getValue());
            }
            for (Prize p : stakes) {
                update(c, "INSERT OR REPLACE INTO stakes(id, duel, player, item, state) VALUES(?,?,?,?,'HELD')",
                        p.id(), p.duel(), p.player(), p.item());
            }
        });
    }

    /**
     * Se puede repetir con otro resultado: vale el ultimo. Lo apostado pasa a los premios de quien gana o, si no gana
     * nadie, a los de su dueno. Devuelve esos premios.
     */
    public List<Prize> finish(Outcome o) {
        List<Prize> given = new ArrayList<>();
        transaction(c -> {
            update(c, "UPDATE duels SET status=?, winner=?, reason=?, ended_at=? WHERE id=?",
                    o.winner() == null ? "CANCELLED" : "FINISHED", o.winner(), o.reason(),
                    System.currentTimeMillis(), o.duel());
            for (var e : o.results().entrySet()) {
                update(c, "UPDATE states SET result=? WHERE duel=? AND player=?", e.getValue(), o.duel(),
                        e.getKey());
            }
            if (o.untouched()) {
                update(c, "UPDATE states SET settled=1 WHERE duel=?", o.duel());
            }
            update(c, "DELETE FROM prizes WHERE duel=?", o.duel());
            addPrizes(c, o.prizes());
            // Si no se llego a tocar a nadie, lo apostado nunca salio de su inventario.
            given.addAll(o.untouched() ? List.of() : stakes(c, "duel=" + o.duel(), o.winner()));
            addPrizes(c, given);
            update(c, "UPDATE stakes SET state=? WHERE duel=?", o.untouched() ? "VOID" : "GIVEN", o.duel());
            for (Movement m : o.payments()) {
                put(c, m);
            }
        });
        return given;
    }

    // lo apostado

    /** Como premios de {@code winner} o, si es null, de quien lo aposto. */
    private static List<Prize> stakes(Connection c, String which, UUID winner) throws SQLException {
        List<Prize> out = new ArrayList<>();
        try (Statement s = c.createStatement(); ResultSet rs = s.executeQuery(
                "SELECT id, duel, player, item FROM stakes WHERE " + which + " ORDER BY id")) {
            while (rs.next()) {
                out.add(new Prize(rs.getLong(1), rs.getLong(2),
                        winner != null ? winner : UUID.fromString(rs.getString(3)), rs.getBytes(4)));
            }
        }
        return out;
    }

    /**
     * Al arrancar: lo apostado en duelos que corto una caida pasa a los premios de su dueno. Su inventario guardado
     * no lo lleva, asi que no sale dos veces. Devuelve cuantos objetos son.
     */
    public int returnStakes() {
        List<Prize> held = new ArrayList<>();
        transaction(c -> {
            held.addAll(stakes(c, "state='HELD'", null));
            addPrizes(c, held);
            update(c, "UPDATE stakes SET state='GIVEN' WHERE state='HELD'");
        });
        return held.size();
    }

    // libro de coins

    private static void put(Connection c, Movement m) throws SQLException {
        update(c, "INSERT OR REPLACE INTO movements(id, duel, player, name, amount, before, state)"
                + " VALUES(?,?,?,?,?,?,?)", m.id(), m.duel(), m.player(), m.name(), m.amount(), m.before(),
                m.state().name());
    }

    public void save(Collection<Movement> movements) {
        transaction(c -> {
            for (Movement m : movements) {
                put(c, m);
            }
        });
    }

    // arranque

    public Unfinished unfinished() {
        try (Statement s = db.connection().createStatement()) {
            long last = 0;
            try (ResultSet rs = s.executeQuery("SELECT MAX(COALESCE((SELECT MAX(id) FROM duels), 0),"
                    + " COALESCE((SELECT MAX(id) FROM movements), 0), COALESCE((SELECT MAX(id) FROM prizes), 0),"
                    + " COALESCE((SELECT MAX(id) FROM stakes), 0))")) {
                last = rs.next() ? rs.getLong(1) : 0;
            }
            List<Long> duels = new ArrayList<>();
            try (ResultSet rs = s.executeQuery("SELECT id FROM duels WHERE status='OPEN' ORDER BY id")) {
                while (rs.next()) {
                    duels.add(rs.getLong(1));
                }
            }
            List<Movement> movements = new ArrayList<>();
            try (ResultSet rs = s.executeQuery("SELECT * FROM movements WHERE state IN ('QUEUED','TRYING')"
                    + " OR duel IN (SELECT id FROM duels WHERE status='OPEN') ORDER BY id")) {
                while (rs.next()) {
                    movements.add(new Movement(rs.getLong("id"), rs.getLong("duel"),
                            UUID.fromString(rs.getString("player")), rs.getString("name"), rs.getLong("amount"),
                            rs.getLong("before"), Movement.State.valueOf(rs.getString("state"))));
                }
            }
            Map<UUID, Long> states = new HashMap<>();
            try (ResultSet rs = s.executeQuery(
                    "SELECT player, MAX(duel) FROM states WHERE settled=0 GROUP BY player")) {
                while (rs.next()) {
                    states.put(UUID.fromString(rs.getString(1)), rs.getLong(2));
                }
            }
            return new Unfinished(last, duels, movements, states);
        } catch (SQLException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Anula los duelos cortados y deja sus coins listas para devolver, todo a la vez. */
    public void recover(Collection<Long> duels, Collection<Movement> movements) {
        transaction(c -> {
            for (long id : duels) {
                update(c, "UPDATE duels SET status='CANCELLED', reason='caida', ended_at=? WHERE id=?",
                        System.currentTimeMillis(), id);
            }
            for (Movement m : movements) {
                put(c, m);
            }
        });
    }

    // estados

    /** Lo que hay que devolverle al jugador de ese duelo, o null si no consta. */
    public byte[] state(long duel, UUID player) {
        try (PreparedStatement ps = db.connection().prepareStatement(
                "SELECT COALESCE(result, pre) FROM states WHERE duel=? AND player=?")) {
            ps.setLong(1, duel);
            ps.setString(2, player.toString());
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getBytes(1) : null;
            }
        } catch (SQLException e) {
            throw new IllegalStateException(e);
        }
    }

    /** El archivo del jugador ya lleva lo de ese duelo y lo de los anteriores. */
    public void settled(UUID player, long duel) {
        transaction(c -> update(c, "UPDATE states SET settled=1 WHERE player=? AND duel<=?", player, duel));
    }

    // premios

    private static void addPrizes(Connection c, Collection<Prize> prizes) throws SQLException {
        for (Prize p : prizes) {
            update(c, "INSERT INTO prizes(id, duel, player, item) VALUES(?,?,?,?)", p.id(), p.duel(), p.player(),
                    p.item());
        }
    }

    /** Los de un duelo se guardan con {@link #finish}. Estos no son de su resultado: {@code duel} va a 0. */
    public void addPrizes(Collection<Prize> prizes) {
        transaction(c -> addPrizes(c, prizes));
    }

    /** Lo que ha ganado y perdido desde siempre: los duelos no se borran. */
    public Score score(UUID player) {
        String id = player.toString();
        try (PreparedStatement ps = db.connection().prepareStatement("SELECT COALESCE(SUM(winner=?), 0), COUNT(*)"
                + " FROM duels WHERE status='FINISHED' AND (a=? OR b=?)")) {
            for (int i = 1; i <= 3; i++) {
                ps.setString(i, id);
            }
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return new Score(rs.getInt(1), rs.getInt(2) - rs.getInt(1));
            }
        } catch (SQLException e) {
            throw new IllegalStateException(e);
        }
    }

    public List<Prize> prizes(UUID player) {
        List<Prize> out = new ArrayList<>();
        try (PreparedStatement ps = db.connection().prepareStatement(
                "SELECT id, duel, item FROM prizes WHERE player=? ORDER BY id")) {
            ps.setString(1, player.toString());
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    out.add(new Prize(rs.getLong(1), rs.getLong(2), player, rs.getBytes(3)));
                }
            }
            return out;
        } catch (SQLException e) {
            throw new IllegalStateException(e);
        }
    }

    public void removePrizes(Collection<Long> ids) {
        transaction(c -> {
            for (long id : ids) {
                update(c, "DELETE FROM prizes WHERE id=?", id);
            }
        });
    }

    /**
     * Borra los inventarios y las apuestas guardados de duelos viejos ya devueltos. El resto del historial ocupa poco
     * y se queda.
     */
    public void purge(long before) {
        transaction(c -> {
            String old = " AND duel IN (SELECT id FROM duels WHERE ended_at < ?)";
            update(c, "DELETE FROM states WHERE settled=1" + old, before);
            update(c, "DELETE FROM stakes WHERE state<>'HELD'" + old, before);
        });
    }
}
