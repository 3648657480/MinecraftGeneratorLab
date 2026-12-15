package com.farlands.g1.mixin;

import com.farlands.g1.window.VerticalSpawn;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.storage.LevelData.RespawnData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ServerLevel.class)
public class ServerLevelVerticalSpawnMixin {
    @ModifyVariable(method = "setRespawnData", at = @At("HEAD"), argsOnly = true)
    private RespawnData farlands$absoluteSpawn(RespawnData data) {
        return VerticalSpawn.absolute((ServerLevel) (Object) this, data);
    }

    @Inject(method = "getRespawnData", at = @At("RETURN"), cancellable = true)
    private void farlands$localSpawn(CallbackInfoReturnable<RespawnData> cir) {
        cir.setReturnValue(VerticalSpawn.local((ServerLevel) (Object) this, cir.getReturnValue(), true));
    }
}
