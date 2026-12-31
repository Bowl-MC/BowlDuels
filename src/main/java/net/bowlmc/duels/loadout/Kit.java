package net.bowlmc.duels.loadout;

import org.bukkit.inventory.ItemStack;

/**
 * Un kit guardado. {@code id} es el de la base de datos y los registros. {@code name} es lo que se ve, como lo
 * escribio el dueno. {@code icon} es el objeto del menu y {@code items} son los 41 huecos: no se modifican, se copian.
 */
public record Kit(String id, String name, ItemStack icon, ItemStack[] items) {
}
