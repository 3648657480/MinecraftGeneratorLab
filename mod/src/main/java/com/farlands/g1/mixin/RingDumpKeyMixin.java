package com.farlands.g1.mixin;

import com.farlands.g1.client.RingDump;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(KeyboardHandler.class)
abstract class RingDumpKeyMixin {
    @Inject(method = "keyPress", at = @At("HEAD"))
    private void farlands$dumpRing(long window, int action, KeyEvent event, CallbackInfo ci) {
        if (action != InputConstants.PRESS || event.key() != InputConstants.KEY_F9) return;
        var minecraft = Minecraft.getInstance();
        if ((window == 0 || window == minecraft.getWindow().handle())
                && InputConstants.isKeyDown(InputConstants.KEY_F9)) {
            RingDump.capture(minecraft);
        }
    }
}
