package net.bowlmc.duels.storage;

import java.util.UUID;

/** Un duelo guardado. {@code kit} null es con inventario propio. */
public record DuelRow(long id, UUID a, String aName, UUID b, String bName, String kit, long bet) {
}
