package com.farlands.g1.window.storage;

import com.farlands.g1.window.MovingOrigin.Address;
import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.math.BigInteger;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import org.slf4j.Logger;

/** Per-level tracked origin state, accessed on the server thread. */
public final class MovingOriginStorage {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final Address ZERO = new Address(BigInteger.ZERO, BigInteger.ZERO, BigInteger.ZERO);

    private static final String RUNTIME_PREFIX = "frame-v1 ";

    private final Path originFile;
    private Address origin = ZERO;
    private Address runtimeOrigin = ZERO;
    private String writtenOrigin;

    public MovingOriginStorage(Path directory) {
        originFile = directory.resolve("farlands-origin.txt");
        try {
            String saved = Files.readString(originFile).strip();
            boolean runtime = saved.startsWith(RUNTIME_PREFIX);
            String[] coordinates = (runtime ? saved.substring(RUNTIME_PREFIX.length()) : saved).split("\\s+");
            if (coordinates.length != 3) {
                throw new IOException("Expected three section coordinates");
            }
            origin = new Address(new BigInteger(coordinates[0]), new BigInteger(coordinates[1]),
                    new BigInteger(coordinates[2]));
            if (runtime) {
                runtimeOrigin = origin;
            }
            // Untagged files record a window centre from the old tracking path.
            writtenOrigin = saved;
        } catch (NoSuchFileException ignored) {
            LOGGER.warn("[FarStore] missing origin path={}, starting in zero frame", originFile);
        } catch (IOException | RuntimeException e) {
            LOGGER.error("[FarStore] read origin failed path={}", originFile, e);
            throw new IllegalStateException("Cannot establish world frame from " + originFile, e);
        }
        LOGGER.info("[FarStore] origin path={} section={}", originFile, origin);
    }

    public Address runtimeOrigin() {
        return runtimeOrigin;
    }

    public void setOrigin(Address section) {
        origin = section;
    }

    public void saveOrigin(Address runtime) {
        Address section = runtime == null ? origin : runtime;
        String saved = (runtime == null ? "" : RUNTIME_PREFIX)
                + section.x() + " " + section.y() + " " + section.z();
        if (saved.equals(writtenOrigin)) {
            return;
        }
        try {
            Path directory = originFile.getParent();
            Files.createDirectories(directory);
            Path temp = Files.createTempFile(directory, "farlands-origin-", ".tmp");
            try {
                Files.writeString(temp, saved + "\n");
                Files.move(temp, originFile, StandardCopyOption.ATOMIC_MOVE,
                        StandardCopyOption.REPLACE_EXISTING);
                writtenOrigin = saved;
            } finally {
                Files.deleteIfExists(temp);
            }
        } catch (IOException | RuntimeException e) {
            LOGGER.error("[FarStore] save origin failed path={}", originFile, e);
        }
    }
}
