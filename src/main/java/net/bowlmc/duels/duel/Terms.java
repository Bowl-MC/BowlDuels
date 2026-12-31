package net.bowlmc.duels.duel;

import java.util.Map;
import net.bowlmc.duels.loadout.Kit;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;

/**
 * Las condiciones de un reto.
 *
 * @param kit null si es con inventario propio
 * @param bet si se apuesta: al aceptar, los dos deciden el que en el menu de la apuesta
 * @param shown con inventario propio, copia de lo que llevaba quien reta: es lo que ve el otro antes de aceptar
 * @param promised con inventario propio, cuanto llevaba de cada cosa al confirmar
 */
public record Terms(Kit kit, boolean bet, ItemStack[] shown, Map<Material, Integer> promised) {
    public boolean own() {
        return kit == null;
    }
}
