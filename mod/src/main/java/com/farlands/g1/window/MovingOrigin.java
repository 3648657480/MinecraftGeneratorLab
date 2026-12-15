package com.farlands.g1.window;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Single-player section window. Commit and deliver I/O results on the owner thread.
 * The caller owns world data and persistence. A slot retains its request and
 * section across overlapping window positions.
 */
public final class MovingOrigin<S> {
    public record Address(BigInteger x, BigInteger y, BigInteger z) {
        public Address {
            Objects.requireNonNull(x);
            Objects.requireNonNull(y);
            Objects.requireNonNull(z);
        }

        public static Address fromBlocks(BigInteger x, BigInteger y, BigInteger z) {
            return new Address(x.shiftRight(4), y.shiftRight(4), z.shiftRight(4));
        }

        public Address plus(int dx, int dy, int dz) {
            return new Address(add(x, dx), add(y, dy), add(z, dz));
        }

        private static BigInteger add(BigInteger value, int offset) {
            return offset == 0 ? value : value.add(BigInteger.valueOf(offset));
        }
    }

    public record Origin(Address section, double x, double y, double z) {
        public Origin {
            Objects.requireNonNull(section);
            if (!(insideSection(x) && insideSection(y) && insideSection(z))) {
                throw new IllegalArgumentException("Origin must use section-local coordinates");
            }
        }

        private static boolean insideSection(double coordinate) {
            return coordinate >= 0 && coordinate < 16;
        }
    }

    public static final class Request {
        private final Address address;

        private Request(Address address) {
            this.address = address;
        }

        public Address address() {
            return address;
        }
    }

    public record Released<S>(Address address, S section) {}

    public record Change<S>(List<Request> requests, List<Request> cancelled,
                            List<Released<S>> released, int entered, int left) {}

    private static final class Slot<S> {
        private final Request request;
        private S section;

        private Slot(Request request) {
            this.request = request;
        }
    }

    @FunctionalInterface
    private interface SectionOffsetConsumer {
        void accept(int x, int y, int z);
    }

    private final int radius;
    private final int diameter;
    private final int[][] halfWidth;
    private final List<Slot<S>> slots;
    private Origin origin;
    private int headX;
    private int headY;
    private int headZ;

    public MovingOrigin(int radius) {
        if (radius < 1) {
            throw new IllegalArgumentException("Radius must be positive");
        }
        this.radius = radius;
        diameter = Math.addExact(Math.multiplyExact(2, radius), 1);
        int capacity = Math.multiplyExact(Math.multiplyExact(diameter, diameter), diameter);
        slots = new ArrayList<>(Collections.nCopies(capacity, null));
        halfWidth = new int[diameter][diameter];
        for (int y = -radius; y <= radius; y++) {
            for (int z = -radius; z <= radius; z++) {
                int squaredWidth = radius * radius - y * y - z * z;
                halfWidth[y + radius][z + radius] =
                        squaredWidth < 0 ? -1 : (int) Math.sqrt(squaredWidth);
            }
        }
    }

    public Origin origin() {
        return origin;
    }

    // The owner calls this at the tick boundary, before any local simulation.
    public Change<S> commit(Origin next) {
        Objects.requireNonNull(next);
        if (origin != null && origin.section().equals(next.section())) {
            origin = next;
            return new Change<>(List.of(), List.of(), List.of(), 0, 0);
        }

        Address destination = next.section();
        Address previous = origin == null ? null : origin.section();
        int limit = diameter - 1;
        int dx = previous == null ? diameter : boundedDifference(destination.x(), previous.x(), limit);
        int dy = previous == null ? diameter : boundedDifference(destination.y(), previous.y(), limit);
        int dz = previous == null ? diameter : boundedDifference(destination.z(), previous.z(), limit);
        boolean boxesOverlap = dx != diameter && dy != diameter && dz != diameter;

        // Clear leaving slots before entering sections can reuse them.
        ArrayList<Request> cancelled = new ArrayList<>();
        ArrayList<Released<S>> released = new ArrayList<>();
        int left = previous == null ? 0 : difference(boxesOverlap, dx, dy, dz, (x, y, z) -> {
            Slot<S> departing = slots.set(slot(x, y, z), null);
            if (departing.section == null) {
                cancelled.add(departing.request);
            } else {
                released.add(new Released<>(departing.request.address(), departing.section));
            }
        });
        headX = boxesOverlap ? Math.floorMod(headX + dx, diameter) : 0;
        headY = boxesOverlap ? Math.floorMod(headY + dy, diameter) : 0;
        headZ = boxesOverlap ? Math.floorMod(headZ + dz, diameter) : 0;
        origin = next;

        ArrayList<Request> landing = new ArrayList<>(7);
        ArrayList<Request> shell = new ArrayList<>();
        int entered = difference(boxesOverlap, -dx, -dy, -dz, (x, y, z) -> {
            Request request = new Request(destination.plus(x, y, z));
            slots.set(slot(x, y, z), new Slot<>(request));
            if (Math.abs(x) + Math.abs(y) + Math.abs(z) <= 1) {
                landing.add(request);
            } else {
                shell.add(request);
            }
        });
        landing.addAll(shell);
        return new Change<>(List.copyOf(landing), List.copyOf(cancelled),
                List.copyOf(released), entered, left);
    }

    /**
     * Installs a result only if the exact request still owns its slot. The
     * permanent store may independently retain results after they leave the window.
     */
    public boolean complete(Request request, S section) {
        Objects.requireNonNull(request);
        Objects.requireNonNull(section);
        if (origin == null) {
            return false;
        }
        Address address = request.address();
        Address center = origin.section();
        int x = boundedDifference(address.x(), center.x(), radius);
        int y = boundedDifference(address.y(), center.y(), radius);
        int z = boundedDifference(address.z(), center.z(), radius);
        if (!contains(x, y, z)) {
            return false;
        }
        Slot<S> loaded = slots.get(slot(x, y, z));
        if (loaded != null && loaded.request == request && loaded.section == null) {
            loaded.section = section;
            return true;
        }
        return false;
    }

    // Local reads never construct or hash an absolute coordinate.
    public S get(int localX, int localY, int localZ) {
        if (origin == null || !contains(localX, localY, localZ)) {
            return null;
        }
        Slot<S> loaded = slots.get(slot(localX, localY, localZ));
        return loaded == null ? null : loaded.section;
    }

    private boolean contains(int x, int y, int z) {
        return x >= -radius && x <= radius && Math.abs(x) <= width(y, z);
    }

    private int width(int y, int z) {
        if (y < -radius || y > radius || z < -radius || z > radius) {
            return -1;
        }
        return halfWidth[y + radius][z + radius];
    }

    private int slot(int x, int y, int z) {
        int ix = Math.floorMod(x + headX, diameter);
        int iy = Math.floorMod(y + headY, diameter);
        int iz = Math.floorMod(z + headZ, diameter);
        return (ix * diameter + iy) * diameter + iz;
    }

    /**
     * Visit only the current sphere's cells absent from a second sphere.
     * Each (y,z) row has one contiguous x interval, so row work is quadratic
     * in the radius and overlapping cells do not need a lookup.
     */
    private int difference(boolean overlap, int dx, int dy, int dz, SectionOffsetConsumer visit) {
        int visited = 0;
        for (int y = -radius; y <= radius; y++) {
            for (int z = -radius; z <= radius; z++) {
                int ours = width(y, z);
                if (ours < 0) {
                    continue;
                }
                int theirs = overlap ? width(y - dy, z - dz) : -1;
                int firstShared = theirs < 0 ? ours + 1 : Math.max(-ours, dx - theirs);
                int lastShared = theirs < 0 ? ours : Math.min(ours, dx + theirs);
                if (firstShared > lastShared) {
                    firstShared = ours + 1;
                    lastShared = ours;
                }
                for (int x = -ours; x < firstShared; x++) {
                    visit.accept(x, y, z);
                    visited++;
                }
                for (int x = lastShared + 1; x <= ours; x++) {
                    visit.accept(x, y, z);
                    visited++;
                }
            }
        }
        return visited;
    }

    // A positive out-of-range sentinel also handles enormous negative jumps.
    private static int boundedDifference(BigInteger target, BigInteger base, int bound) {
        if (target.equals(base)) {
            return 0;
        }
        BigInteger difference = target.subtract(base);
        if (difference.bitLength() <= 31) {
            int value = difference.intValue();
            if (value >= -bound && value <= bound) {
                return value;
            }
        }
        return bound + 1;
    }

}
