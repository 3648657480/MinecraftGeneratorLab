package com.generatorlab.core;

import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

/** Small child-process helper for the cross-process install lock test. */
public final class TerrainLockProbe {
    private TerrainLockProbe() {
    }

    public static void main(String[] args) throws Exception {
        try (FileChannel channel = FileChannel.open(Path.of(args[0]),
                StandardOpenOption.CREATE, StandardOpenOption.WRITE);
             FileLock ignored = channel.lock()) {
            System.out.println("LOCKED");
            System.out.flush();
            Thread.sleep(30000);
        }
    }
}
