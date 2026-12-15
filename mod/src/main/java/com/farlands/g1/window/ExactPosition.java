package com.farlands.g1.window;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.RoundingMode;
import java.util.regex.Pattern;
import net.minecraft.world.phys.Vec3;

/** Decimal block coordinates before projection into the runtime frame. */
public record ExactPosition(BigDecimal x, BigDecimal y, BigDecimal z) {
    private static final BigDecimal DOUBLE_INTEGER_LIMIT = BigDecimal.valueOf(1L << 53);
    private static final String DECIMAL = "([+-]?(?:[0-9]++(?:\\.[0-9]*+)?|\\.[0-9]++)(?:[eE][+-]?[0-9]++)?)";
    private static final Pattern SELF_TELEPORT =
            Pattern.compile("/?(tp|teleport) +(?:(@s) +)?" + DECIMAL + " +" + DECIMAL + " +" + DECIMAL + " *");

    public record Teleport(String command, boolean explicitSelf, ExactPosition position) {}

    public static Teleport parseTeleport(String raw) {
        if (!(raw.startsWith("tp ") || raw.startsWith("teleport ")
                || raw.startsWith("/tp ") || raw.startsWith("/teleport "))) return null;
        var match = SELF_TELEPORT.matcher(raw);
        if (!match.matches()) return null;
        try {
            var position = new ExactPosition(new BigDecimal(match.group(3)), new BigDecimal(match.group(4)),
                    new BigDecimal(match.group(5)));
            if (position.x.abs().compareTo(DOUBLE_INTEGER_LIMIT) > 0
                    || position.y.abs().compareTo(DOUBLE_INTEGER_LIMIT) > 0
                    || position.z.abs().compareTo(DOUBLE_INTEGER_LIMIT) > 0) {
                return new Teleport(match.group(1), match.group(2) != null, position);
            }
        } catch (NumberFormatException ignored) {
            // Leave exponents outside BigDecimal's range to the existing command parser.
        }
        return null;
    }

    public Vec3 local(FrameCoordinates frame) {
        return new Vec3(local(x, frame.blocks().blockXFromLocal(0)), local(y, frame.blocks().blockYFromLocal(0)),
                local(z, frame.blocks().blockZFromLocal(0)));
    }

    public FrameCoordinates destinationFrame(FrameCoordinates frame, boolean shiftXz, boolean shiftY) {
        var origin = frame.sectionOrigin();
        return new FrameCoordinates(new MovingOrigin.Address(shiftXz ? section(x) : origin.x(),
                shiftY ? section(y) : origin.y(), shiftXz ? section(z) : origin.z()));
    }

    private static BigInteger section(BigDecimal blocks) {
        return forProjection(blocks).setScale(0, RoundingMode.FLOOR).toBigIntegerExact().shiftRight(4);
    }

    private static double local(BigDecimal blocks, BigInteger origin) {
        return origin.signum() == 0 ? blocks.doubleValue()
                : forProjection(blocks).subtract(new BigDecimal(origin)).doubleValue();
    }

    private static BigDecimal forProjection(BigDecimal blocks) {
        // Avoid expanding arbitrarily tiny exponents while keeping the sign for floor division.
        if (blocks.signum() == 0) return BigDecimal.ZERO;
        if ((long) blocks.scale() - blocks.precision() > 340) {
            return BigDecimal.valueOf(blocks.signum(), 341);
        }
        return blocks;
    }

    @Override
    public String toString() {
        return "(" + format(x) + "," + format(y) + "," + format(z) + ")";
    }

    private static String format(BigDecimal blocks) {
        return blocks.scale() <= 0 ? blocks.toPlainString() : blocks.toString();
    }
}
