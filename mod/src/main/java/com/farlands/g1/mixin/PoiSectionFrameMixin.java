package com.farlands.g1.mixin;

import com.farlands.g1.window.PoiSectionFrame;
import java.util.ArrayList;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.Holder;
import net.minecraft.world.entity.ai.village.poi.PoiRecord;
import net.minecraft.world.entity.ai.village.poi.PoiSection;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(PoiSection.class)
public abstract class PoiSectionFrameMixin implements PoiSectionFrame {
    @Shadow @Final private Map<Holder<PoiType>, Set<PoiRecord>> byType;
    @Unique private boolean farlands$staleTypeIndex;

    @Override
    public boolean farlands$needsRehash() {
        return farlands$staleTypeIndex;
    }

    @Override
    public void farlands$setNeedsRehash(boolean value) {
        farlands$staleTypeIndex = value;
    }

    @Inject(method = "getRecords", at = @At("HEAD"))
    private void farlands$beforeQuery(CallbackInfoReturnable<?> cir) {
        farlands$rehash();
    }

    @Inject(method = "add(Lnet/minecraft/world/entity/ai/village/poi/PoiRecord;)Z", at = @At("HEAD"))
    private void farlands$beforeAdd(CallbackInfoReturnable<Boolean> cir) {
        farlands$rehash();
    }

    @Inject(method = "remove", at = @At("HEAD"))
    private void farlands$beforeRemove(CallbackInfo ci) {
        farlands$rehash();
    }

    @Unique
    private void farlands$rehash() {
        if (farlands$staleTypeIndex) {
            for (var group : byType.values()) {
                var records = new ArrayList<>(group);
                group.clear();
                group.addAll(records);
            }
            farlands$staleTypeIndex = false;
        }
    }
}
