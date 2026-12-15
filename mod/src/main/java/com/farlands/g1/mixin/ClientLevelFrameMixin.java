package com.farlands.g1.mixin;

import com.farlands.g1.client.ClientFrameLevel;
import com.farlands.g1.client.LightMeshDirty;
import com.farlands.g1.client.MeshAudit;
import com.farlands.g1.client.MeshProbe;
import com.farlands.g1.client.RingAuto;
import com.farlands.g1.client.SectionPrecompile;
import com.farlands.g1.window.FrameCoordinates;
import java.util.Deque;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientChunkCache;
import net.minecraft.client.multiplayer.ClientLevel;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientLevel.class)
public abstract class ClientLevelFrameMixin implements ClientFrameLevel {
    @Shadow @Final private ClientChunkCache chunkSource;
    @Shadow @Final private Deque<Runnable> lightUpdateQueue;
    @Unique private State farlands$clientFrame = State.INITIAL;
    @Unique private final LightMeshDirty farlands$lightMeshDirty = new LightMeshDirty();
    @Unique private final MeshProbe farlands$meshProbe = MeshProbe.ENABLED ? new MeshProbe() : null;
    @Unique private final RingAuto farlands$ringAuto = new RingAuto();
    @Unique private final MeshAudit farlands$meshAudit = new MeshAudit();
    @Unique private final SectionPrecompile farlands$sectionPrecompile = new SectionPrecompile();

    @Override
    public SectionPrecompile farlands$sectionPrecompile() {
        return farlands$sectionPrecompile;
    }

    @Override
    public MeshAudit farlands$meshAudit() {
        return farlands$meshAudit;
    }

    @Override
    public RingAuto farlands$ringAuto() {
        return farlands$ringAuto;
    }

    @Override
    public MeshProbe farlands$meshProbe() {
        return farlands$meshProbe;
    }

    @Override
    public LightMeshDirty farlands$lightMeshDirty() {
        return farlands$lightMeshDirty;
    }

    @Inject(method = "<init>", at = @At("RETURN"))
    private void farlands$startInServerFrame(CallbackInfo ci) {
        var server = Minecraft.getInstance().getSingleplayerServer();
        if (server == null) {
            return;
        }
        var level = server.getLevel(((ClientLevel) (Object) this).dimension());
        if (level != null) {
            var frame = FrameCoordinates.of(level);
            // Login chunks and entities already arrive in this frame. Set metadata without moving them.
            farlands$clientFrame = new State(0, frame.sectionOrigin());
        }
    }

    @Override
    public State farlands$frame() {
        return farlands$clientFrame;
    }

    @Override
    public void farlands$setFrame(State frame) {
        farlands$clientFrame = frame;
    }

    @Override
    public void farlands$drainFrameLightUpdates() {
        Runnable task;
        while ((task = lightUpdateQueue.pollFirst()) != null) {
            task.run();
        }
        chunkSource.getLightEngine().runLightUpdates();
    }
}
