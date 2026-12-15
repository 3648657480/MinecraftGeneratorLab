package com.farlands.g1.window.storage;

import com.farlands.g1.window.FrameCoordinates;
import com.mojang.logging.LogUtils;
import java.math.BigDecimal;
import java.util.Optional;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;

/** Pos is absolute on disk. Once the level frame exists, decode Pos into local coordinates exactly once. */
public final class FrameEntityPositions {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final String EXACT_POS = "farlands:absolute_pos";
    private static final String EXACT_Y = "farlands:absolute_y";

    private FrameEntityPositions() {}

    public static Vec3 translate(Vec3 pos, FrameCoordinates frame, boolean save) {
        if (frame.isIdentity()) {
            return pos;
        }
        double dx = frame.blocks().blockXFromLocal(0).doubleValue();
        double dy = frame.blocks().blockYFromLocal(0).doubleValue();
        double dz = frame.blocks().blockZFromLocal(0).doubleValue();
        return new Vec3(save ? pos.x + dx : pos.x - dx, save ? pos.y + dy : pos.y - dy, save ? pos.z + dz : pos.z - dz);
    }

    public static void position(CompoundTag tag, FrameCoordinates frame, boolean save) {
        if (frame.isIdentity() && !tag.contains(EXACT_Y)) return;
        tag.read("Pos", Vec3.CODEC).ifPresent(pos -> {
            var translated = translate(pos, frame, save);
            var offset = new BigDecimal(frame.blocks().blockYFromLocal(0));
            if (save && offset.signum() != 0) {
                tag.putString(EXACT_Y, offset.add(BigDecimal.valueOf(pos.y)).toPlainString());
            } else if (!save) {
                double localY = tag.getString(EXACT_Y).map(BigDecimal::new)
                        .map(y -> y.subtract(offset).doubleValue()).orElse(translated.y);
                translated = new Vec3(translated.x, localY, translated.z);
                tag.remove(EXACT_Y);
            }
            tag.store("Pos", Vec3.CODEC, translated);
        });
    }

    public static void entity(CompoundTag tag, FrameCoordinates frame, boolean save) {
        if (!frame.isIdentity()) {
            position(tag, frame, save);
            entities(tag, "Passengers", frame, save);
        }
    }

    public static void entities(CompoundTag tag, String key, FrameCoordinates frame, boolean save) {
        if (!frame.isIdentity()) {
            for (var element : tag.getListOrEmpty(key)) {
                if (element instanceof CompoundTag entry) {
                    entity(entry, frame, save);
                }
            }
        }
    }

    public static void exactEntities(CompoundTag tag, String key, FrameCoordinates frame, boolean save) {
        for (var element : tag.getListOrEmpty(key)) {
            if (element instanceof CompoundTag entry) {
                if (save) {
                    entry.read("Pos", Vec3.CODEC).ifPresent(pos -> writeExact(entry, pos, frame));
                } else {
                    var exact = readExact(entry, frame);
                    if (exact.isPresent()) {
                        entry.store("Pos", Vec3.CODEC, exact.get());
                        entry.remove(EXACT_POS);
                    } else {
                        position(entry, frame, false);
                    }
                }
                exactEntities(entry, "Passengers", frame, save);
            }
        }
    }

    private static void writeExact(CompoundTag tag, Vec3 local, FrameCoordinates frame) {
        var exact = new CompoundTag();
        exact.putString("x", new BigDecimal(frame.blocks().blockXFromLocal(0))
                .add(BigDecimal.valueOf(local.x)).toPlainString());
        if (frame.sectionOrigin().y().signum() == 0) {
            exact.putDouble("y", local.y);
        } else {
            exact.putString("y", new BigDecimal(frame.blocks().blockYFromLocal(0))
                    .add(BigDecimal.valueOf(local.y)).toPlainString());
        }
        exact.putString("z", new BigDecimal(frame.blocks().blockZFromLocal(0))
                .add(BigDecimal.valueOf(local.z)).toPlainString());
        tag.put(EXACT_POS, exact);
        tag.remove("Pos");
    }

    public static Optional<Vec3> readExact(CompoundTag tag, FrameCoordinates frame) {
        return tag.getCompound(EXACT_POS).map(exact -> new Vec3(
                new BigDecimal(exact.getString("x").orElseThrow())
                        .subtract(new BigDecimal(frame.blocks().blockXFromLocal(0))).doubleValue(),
                exact.getString("y").map(y -> new BigDecimal(y)
                        .subtract(new BigDecimal(frame.blocks().blockYFromLocal(0))).doubleValue())
                        .orElseGet(() -> exact.getDouble("y").orElseThrow()
                                - frame.blocks().blockYFromLocal(0).doubleValue()),
                new BigDecimal(exact.getString("z").orElseThrow())
                        .subtract(new BigDecimal(frame.blocks().blockZFromLocal(0))).doubleValue()));
    }

    static Optional<BigDecimal> readAbsoluteY(CompoundTag tag) {
        var exact = tag.getCompoundOrEmpty(EXACT_POS);
        return tag.getString(EXACT_Y).map(BigDecimal::new)
                .or(() -> exact.getString("y").map(BigDecimal::new))
                .or(() -> exact.getDouble("y").map(BigDecimal::valueOf))
                .or(() -> tag.read("Pos", Vec3.CODEC).map(pos -> BigDecimal.valueOf(pos.y)));
    }

    public static void player(CompoundTag tag, ServerLevel level, boolean save) {
        player(tag, level, FrameCoordinates.of(level), save);
    }

    public static void player(CompoundTag tag, ServerLevel level, FrameCoordinates frame, boolean save) {
        if (!frame.isIdentity()) {
            position(tag, frame, save);
            tag.getCompound("RootVehicle").flatMap(vehicle -> vehicle.getCompound("Entity"))
                    .ifPresent(vehicle -> entity(vehicle, frame, save));
        }
        // A pearl may belong to a shifted dimension even when the player's frame is zero.
        for (var element : tag.getListOrEmpty("ender_pearls")) {
            if (element instanceof CompoundTag pearl) {
                pearl.read("ender_pearl_dimension", Level.RESOURCE_KEY_CODEC)
                        .map(level.getServer()::getLevel)
                        .ifPresent(pearlLevel -> entity(pearl, FrameCoordinates.of(pearlLevel), save));
            }
        }
    }

    public static double verify(Entity entity, Vec3 saved, FrameCoordinates frame) {
        Vec3 absolute = translate(entity.position(), frame, true);
        double squared = absolute.distanceToSqr(saved);
        if (!(squared < 1e-12)) {
            throw new IllegalStateException("[Frame] entity-save-v1 position mismatch uuid=" + entity.getUUID()
                    + " saved=" + saved + " loaded=" + absolute + " frame=" + frame.sectionOrigin());
        }
        return Math.sqrt(squared);
    }

    public static double verifyLocal(Entity entity, Vec3 expected) {
        double squared = entity.position().distanceToSqr(expected);
        if (!(squared < 1e-12)) {
            throw new IllegalStateException("[Frame] local position mismatch uuid=" + entity.getUUID()
                    + " expected=" + expected + " loaded=" + entity.position());
        }
        return Math.sqrt(squared);
    }

    public static void report(Entity entity, double error) {
        LOGGER.info("[Frame] entity-save-v1 position ok type={} uuid={} error={}",
                entity.getType(), entity.getUUID(), error);
    }
}
