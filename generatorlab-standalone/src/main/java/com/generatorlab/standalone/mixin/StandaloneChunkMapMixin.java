package com.generatorlab.standalone.mixin;

import com.generatorlab.standalone.StandaloneGeneratorRuntime;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.core.HolderGetter;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.synth.NormalNoise;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ChunkMap.class)
public class StandaloneChunkMapMixin {
    @WrapOperation(method = "<init>", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/levelgen/RandomState;create(Lnet/minecraft/core/HolderGetter;"
                    + "JLnet/minecraft/world/level/levelgen/NoiseGeneratorSettings;)"
                    + "Lnet/minecraft/world/level/levelgen/RandomState;"))
    private RandomState glab$createRouter(HolderGetter<NormalNoise> noises, long seed,
            NoiseGeneratorSettings settings, Operation<RandomState> original,
            @Local(argsOnly = true) ServerLevel level) {
        if (StandaloneGeneratorRuntime.appliesTo(level.dimension())) {
            var router = StandaloneGeneratorRuntime.createRouter(settings.noiseRouter(), seed);
            System.out.println("[GeneratorLab] " + StandaloneGeneratorRuntime.VERSION + " router seed=" + seed
                    + " id=" + StandaloneGeneratorRuntime.generatorId()
                    + " documentHash=" + StandaloneGeneratorRuntime.documentHash()
                    + " dimension=" + level.dimension().identifier());
            System.out.flush();
            return RandomState.create(noises, seed, settings.useLegacyRandomSource(),
                    settings.defaultBlock(), settings.seaLevel(), router);
        }
        return original.call(noises, seed, settings);
    }
}
