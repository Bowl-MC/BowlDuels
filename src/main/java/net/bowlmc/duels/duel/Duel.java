package net.bowlmc.duels.duel;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.bowlmc.duels.arena.Arena;
import net.bowlmc.duels.domain.Movement;
import net.bowlmc.duels.domain.Snapshot;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** Un duelo desde que los dos aceptan. */
public final class Duel {
    /**
     * WAITING: coins retenidas, sin arena. ENTERING: guardando su estado. COUNTDOWN y FIGHT: en la arena. ENDING: ya se
     * sabe quien gana y siguen dentro. SETTLING: guardando el resultado.
     */
    public enum Phase { WAITING, ENTERING, COUNTDOWN, FIGHT, ENDING, SETTLING, CLOSED }

    static final class Side {
        final UUID id;
        final String name;
        /** Con inventario propio, lo que llevaba al confirmar. */
        final Map<Material, Integer> promised;
        Snapshot pre;
        /** Su inventario de antes, el mismo que lleva {@link #pre} en bytes. */
        ItemStack[] items;
        /** Se fue a mitad. */
        boolean left;
        /** Con inventario propio, lo que llevaba al irse. */
        ItemStack[] leftWith;
        /** Con inventario propio, lo que llevaba al hacer la cuenta del final. */
        ItemStack[] counted;
        /** Ya tiene lo suyo. */
        boolean returned;
        /** Ya se le ha dicho que le toca pero no puede entrar. */
        boolean warned;

        Side(Player p, Map<Material, Integer> promised) {
            this.id = p.getUniqueId();
            this.name = p.getName();
            this.promised = promised;
        }

        Player player() {
            return Bukkit.getPlayer(id);
        }
    }

    final long id;
    final Terms terms;
    final Side[] sides;
    /** Coins retenidas de verdad. */
    final List<Movement> held = new ArrayList<>();
    /** Se estan cobrando ahora mismo. */
    boolean charging;
    /** Motivo por el que hay que anularlo en cuanto acabe el cobro, o null. */
    String cancelled;
    Map<String, String> cancelledArgs = Map.of();
    /** Lo que hay que pagar al acabar. Null hasta entonces: solo se calcula una vez. */
    List<Movement> payments;
    /** Lo que habia por el suelo al acabar. */
    final List<Spoils.Loose> ground = new ArrayList<>();
    Phase phase = Phase.WAITING;
    Arena arena;
    /** Cuando empezo la fase actual. */
    long since;
    int shownSecond = -1;
    boolean warnedLimit;
    int winner = -1;
    String reason = "";
    /** Alguien se desconecto: se espera un momento por si se han caido los dos. 0 si no. */
    long leftAt;
    boolean announced;
    int settleTries;

    Duel(long id, Terms terms, Side a, Side b) {
        this.id = id;
        this.terms = terms;
        this.sides = new Side[] {a, b};
    }

    int sideOf(UUID player) {
        return sides[0].id.equals(player) ? 0 : 1;
    }

    Side side(UUID player) {
        return sides[sideOf(player)];
    }

    public Phase phase() {
        return phase;
    }

    public Arena arena() {
        return arena;
    }

    public boolean own() {
        return terms.own();
    }

    public boolean has(UUID player) {
        return sides[0].id.equals(player) || sides[1].id.equals(player);
    }

    /** Estan dentro de la arena. */
    public boolean inside() {
        return phase.ordinal() >= Phase.COUNTDOWN.ordinal() && phase != Phase.CLOSED;
    }
}
