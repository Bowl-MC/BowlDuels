package net.bowlmc.duels.storage;

import java.util.UUID;

/**
 * Un duelo guardado. {@code kit} null es con inventario propio.
 *
 * @param betA coins que apuesta {@code a}
 * @param betB coins que apuesta {@code b}
 */
public record DuelRow(long id, UUID a, String aName, UUID b, String bName, String kit, long betA, long betB) {
}
