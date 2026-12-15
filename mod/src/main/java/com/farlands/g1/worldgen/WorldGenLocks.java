package com.farlands.g1.worldgen;

import java.util.ArrayList;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;

public final class WorldGenLocks {
    private static final boolean REGION_RESERVATIONS = com.farlands.g1.util.TenStackTrial.flag("farlands.worldgen.regionReservations");
    private static final int RADIUS = 2;
    private static final int SIDE = 2 * RADIUS + 1;
    private final ConcurrentHashMap<Cell, LockEntry> locks = new ConcurrentHashMap<>();

    private final ArrayList<Reservation> active = new ArrayList<>();
    private boolean loggedReservation;

    public void runLocked(int centerX, int centerZ, Runnable task) {
        if (REGION_RESERVATIONS) {
            runReserved(centerX, centerZ, task);
            return;
        }
        Cell[] held = new Cell[SIDE * SIDE];
        int count = 0;
        try {
            // Loop order is lexicographic (x, z). Long arithmetic covers the int edges.
            for (long x = (long) centerX - RADIUS; x <= (long) centerX + RADIUS; x++) {
                for (long z = (long) centerZ - RADIUS; z <= (long) centerZ + RADIUS; z++) {
                    Cell cell = new Cell(x, z);
                    LockEntry entry = locks.compute(cell, (key, current) -> {
                        LockEntry reserved = current == null ? new LockEntry() : current;
                        reserved.users++;
                        return reserved;
                    });
                    entry.lock.lock();
                    held[count++] = cell;
                }
            }
            task.run();
        } finally {
            for (int i = count - 1; i >= 0; i--) {
                locks.compute(held[i], (key, entry) -> {
                    entry.lock.unlock();
                    // Reservations include waiters, so the last release can safely remove the cell.
                    return --entry.users == 0 ? null : entry;
                });
            }
        }
    }

    private void runReserved(int x, int z, Runnable task) {
        var reservation = new Reservation(x, z, Thread.currentThread());
        boolean interrupted = false;
        synchronized (active) {
            while (overlapsActive(reservation)) {
                try {
                    active.wait();
                } catch (InterruptedException ignored) {
                    interrupted = true;
                }
            }
            active.add(reservation);
            if (!loggedReservation) {
                loggedReservation = true;
                com.mojang.logging.LogUtils.getLogger().info("[WorldGen] region-reservations-v1 radius={}", RADIUS);
            }
        }
        if (interrupted) Thread.currentThread().interrupt();
        try {
            task.run();
        } finally {
            synchronized (active) {
                active.remove(reservation);
                active.notifyAll();
            }
        }
    }

    private boolean overlapsActive(Reservation candidate) {
        for (int index = 0; index < active.size(); index++) {
            var reservation = active.get(index);
            if (reservation.owner != candidate.owner
                    && Math.abs((long) reservation.x - candidate.x) <= 2L * RADIUS
                    && Math.abs((long) reservation.z - candidate.z) <= 2L * RADIUS) return true;
        }
        return false;
    }

    private record Reservation(int x, int z, Thread owner) {}

    private record Cell(long x, long z) {
    }

    private static final class LockEntry {
        private final ReentrantLock lock = new ReentrantLock();
        private int users;
    }
}
