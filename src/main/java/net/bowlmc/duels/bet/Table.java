package net.bowlmc.duels.bet;

import java.util.List;
import java.util.UUID;
import net.bowlmc.duels.domain.Handshake;
import net.bowlmc.duels.domain.Offer;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

/** Lo que apuestan dos jugadores (lado 0 y lado 1) mientras lo deciden. Hilo principal. */
public final class Table {
    /** Un lado: su dueno, lo que apuesta y su ventana. */
    public static final class Side {
        final UUID id;
        final String name;
        final Offer<ItemStack> offer = new Offer<>();
        Inventory menu;
        /** Hasta cuando puede escribir las coins en el chat. 0 si no las esta escribiendo. */
        long promptUntil;

        Side(Player p) {
            this.id = p.getUniqueId();
            this.name = p.getName();
        }

        public UUID id() {
            return id;
        }

        public Offer<ItemStack> offer() {
            return offer;
        }

        boolean prompting() {
            return promptUntil > 0;
        }

        Player player() {
            return Bukkit.getPlayer(id);
        }
    }

    final List<Side> sides;
    final Handshake handshake;
    /** Decidido o cancelado: sus ventanas ya no hacen nada. */
    boolean closed;
    /** Lo ultimo pintado de los segundos, para no repintar en balde. */
    int painted = -1;
    /** Ultimo paso pintado de la onda del centro. */
    int wave = -1;

    Table(Player a, Player b, Handshake handshake) {
        this.sides = List.of(new Side(a), new Side(b));
        this.handshake = handshake;
    }

    public Side side(int i) {
        return sides.get(i);
    }

    int sideOf(UUID player) {
        return sides.get(0).id.equals(player) ? 0 : 1;
    }
}
