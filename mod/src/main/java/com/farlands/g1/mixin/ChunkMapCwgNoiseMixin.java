package com.farlands.g1.mixin;

import com.farlands.g1.util.FarConfig;
import com.farlands.g1.worldgen.cwg.CwgNoiseSystem;
import com.farlands.g1.worldgen.generatorlab.GeneratorLabNoiseSystem;
import com.farlands.g1.worldgen.generatorlab.GeneratorLabRuntime;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.core.HolderGetter;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.synth.NormalNoise;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ChunkMap.class)
public class ChunkMapCwgNoiseMixin {
    @WrapOperation(method = "<init>", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/levelgen/RandomState;create(Lnet/minecraft/core/HolderGetter;"
                    + "JLnet/minecraft/world/level/levelgen/NoiseGeneratorSettings;)"
                    + "Lnet/minecraft/world/level/levelgen/RandomState;"))
    private RandomState farlands$cwgRouter(HolderGetter<NormalNoise> noises, long seed,
            NoiseGeneratorSettings settings, Operation<RandomState> original,
            @Local(argsOnly = true) ServerLevel level) {
        if (level.dimension() != Level.OVERWORLD) {
            return original.call(noises, seed, settings);
        }
        if (FarConfig.cwgNoise()) {
            var router = CwgNoiseSystem.createRouter(settings.noiseRouter(), seed);
            System.out.println("[FarLands] " + CwgNoiseSystem.VERSION + " seed=" + seed + " cell=4/8/4");
            System.out.flush();
            return RandomState.create(noises, seed, settings.useLegacyRandomSource(),
                    settings.defaultBlock(), settings.seaLevel(), router);
        }
        if (FarConfig.generatorLabNoise()) {
            var loaded = GeneratorLabRuntime.active();
            if (loaded == null) {
                throw new IllegalStateException("GeneratorLab is selected but no generator bundle is loaded");
            }
            var router = GeneratorLabNoiseSystem.createRouter(settings.noiseRouter(), seed);
            System.out.println("[FarLands] " + GeneratorLabNoiseSystem.VERSION + " seed=" + seed
                    + " id=" + loaded.document().id() + " documentHash=" + loaded.documentHash()
                    + " bundleHash=" + loaded.bundleHash());
            System.out.flush();
            return RandomState.create(noises, seed, settings.useLegacyRandomSource(),
                    settings.defaultBlock(), settings.seaLevel(), router);
        }
        return original.call(noises, seed, settings);
    }
}
