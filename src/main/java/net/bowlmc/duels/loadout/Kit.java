package net.bowlmc.duels.loadout;

import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;

/** Un kit guardado. {@code items} son los 41 huecos y no se modifica: se copia. */
public record Kit(String name, Material icon, ItemStack[] items) {
}
