package com.farlands.g1.client;

import com.farlands.g1.window.MovingOrigin.Address;
import java.math.BigInteger;

public interface ClientFrameLevel {
    record State(long epoch, Address origin) {
        public static final State INITIAL = new State(0,
                new Address(BigInteger.ZERO, BigInteger.ZERO, BigInteger.ZERO));
    }

    State farlands$frame();
    void farlands$setFrame(State frame);
    void farlands$drainFrameLightUpdates();
    LightMeshDirty farlands$lightMeshDirty();
    MeshProbe farlands$meshProbe();
    RingAuto farlands$ringAuto();
    MeshAudit farlands$meshAudit();
    SectionPrecompile farlands$sectionPrecompile();
}
