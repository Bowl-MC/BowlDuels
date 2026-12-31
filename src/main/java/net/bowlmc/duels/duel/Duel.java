package net.bowlmc.duels.duel;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.bowlmc.duels.arena.Arena;
import net.bowlmc.duels.bet.Table;
import net.bowlmc.duels.domain.Movement;
import net.bowlmc.duels.domain.Offer;
import net.bowlmc.duels.domain.Snapshot;
import net.bowlmc.duels.player.Items;
import net.bowlmc.duels.storage.Prize;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** Un duelo desde que los dos aceptan. */
public final class Duel {
    /**
     * BETTING: decidiendo que apuestan, sin nada retenido. WAITING: cobrando las coins, o sin arena. ENTERING:
     * guardando su estado. COUNTDOWN y FIGHT: en la arena. ENDING: ya se sabe quien gana y siguen dentro. SETTLING:
     * guardando el resultado.
     */
    public enum Phase { BETTING, WAITING, ENTERING, COUNTDOWN, FIGHT, ENDING, SETTLING, CLOSED }

    static final class Side {
        final UUID id;
        final String name;
        /** Con inventario propio, lo que llevaba al confirmar. */
        final Map<Material, Integer> promised;
        /** Con inventario propio, cuantos objetos se lleva al ganar. -1 si no toca decirlo. */
        int gained = -1;
        /** Coins que apuesta. */
        long coins;
        /** Objetos que apuesta y de que huecos salen. Siguen en su inventario hasta que entra en la arena. */
        List<Offer.Line<ItemStack>> stake = List.of();
        /** Los mismos objetos en bytes, con su numero: asi se guardan. */
        List<Prize> stored = List.of();
        /** Como estaba antes, ya sin lo que apuesta. */
        Snapshot pre;
        /** El inventario que lleva {@link #pre} en bytes. */
        ItemStack[] items;
        /** Todo lo que llevaba al guardarlo, con lo que apuesta. */
        ItemStack[] whole;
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

        /** Su inventario sin lo que apuesta, o null si ya no lo lleva todo. */
        ItemStack[] withoutStake(ItemStack[] contents) {
            return Offer.without(contents, stake, ItemStack::isSimilar, ItemStack::getAmount, ItemStack::asQuantity);
        }

        int stakeCount() {
            return stake.stream().mapToInt(Offer.Line::amount).sum();
        }

        /** Para los registros. */
        String describeStake() {
            return coins + " coins y " + (stake.isEmpty() ? "ningun objeto"
                    : stake.stream().map(l -> Items.describe(l.item(), l.amount())).toList());
        }
    }

    final long id;
    final Terms terms;
    final Side[] sides;
    /** El menu de la apuesta mientras la deciden, o null. */
    Table table;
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
