package net.bowlmc.duels.domain;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Todo lo que un duelo le cambia a un jugador, en bytes para guardarlo.
 *
 * @param items los 41 huecos del inventario, como los escribe Paper
 */
public record Snapshot(byte[] items, int heldSlot, Place place, Vitals vitals, List<Effect> effects) {
    private static final int VERSION = 1;

    public record Place(String world, double x, double y, double z, float yaw, float pitch) {
    }

    /** Vida, comida, experiencia y modo de juego. */
    public record Vitals(double health, double absorption, int food, float saturation, float exhaustion, int level,
            float progress, int totalExperience, int fireTicks, int freezeTicks, int air, float fall,
            String gameMode, boolean allowFlight, boolean flying, boolean invulnerable) {
    }

    /** {@code duration} -1 es infinito. */
    public record Effect(String type, int duration, int amplifier, boolean ambient, boolean particles,
            boolean icon) {
    }

    public Snapshot withItems(byte[] newItems) {
        return new Snapshot(newItems, heldSlot, place, vitals, effects);
    }

    public byte[] write() {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream o = new DataOutputStream(bytes)) {
            o.writeByte(VERSION);
            o.writeInt(items.length);
            o.write(items);
            o.writeInt(heldSlot);
            o.writeUTF(place.world);
            o.writeDouble(place.x);
            o.writeDouble(place.y);
            o.writeDouble(place.z);
            o.writeFloat(place.yaw);
            o.writeFloat(place.pitch);
            o.writeDouble(vitals.health);
            o.writeDouble(vitals.absorption);
            o.writeInt(vitals.food);
            o.writeFloat(vitals.saturation);
            o.writeFloat(vitals.exhaustion);
            o.writeInt(vitals.level);
            o.writeFloat(vitals.progress);
            o.writeInt(vitals.totalExperience);
            o.writeInt(vitals.fireTicks);
            o.writeInt(vitals.freezeTicks);
            o.writeInt(vitals.air);
            o.writeFloat(vitals.fall);
            o.writeUTF(vitals.gameMode);
            o.writeBoolean(vitals.allowFlight);
            o.writeBoolean(vitals.flying);
            o.writeBoolean(vitals.invulnerable);
            o.writeInt(effects.size());
            for (Effect e : effects) {
                o.writeUTF(e.type);
                o.writeInt(e.duration);
                o.writeInt(e.amplifier);
                o.writeBoolean(e.ambient);
                o.writeBoolean(e.particles);
                o.writeBoolean(e.icon);
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return bytes.toByteArray();
    }

    public static Snapshot read(byte[] data) {
        try (DataInputStream i = new DataInputStream(new ByteArrayInputStream(data))) {
            int version = i.readByte();
            if (version != VERSION) {
                throw new IOException("Estado guardado con otra version: " + version);
            }
            byte[] items = i.readNBytes(i.readInt());
            int held = i.readInt();
            Place place = new Place(i.readUTF(), i.readDouble(), i.readDouble(), i.readDouble(), i.readFloat(),
                    i.readFloat());
            Vitals vitals = new Vitals(i.readDouble(), i.readDouble(), i.readInt(), i.readFloat(), i.readFloat(),
                    i.readInt(), i.readFloat(), i.readInt(), i.readInt(), i.readInt(), i.readInt(), i.readFloat(),
                    i.readUTF(), i.readBoolean(), i.readBoolean(), i.readBoolean());
            List<Effect> effects = new ArrayList<>();
            for (int n = i.readInt(); n > 0; n--) {
                effects.add(new Effect(i.readUTF(), i.readInt(), i.readInt(), i.readBoolean(), i.readBoolean(),
                        i.readBoolean()));
            }
            return new Snapshot(items, held, place, vitals, List.copyOf(effects));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
