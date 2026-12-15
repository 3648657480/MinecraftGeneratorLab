package com.farlands.g1.patch;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

import java.util.Set;

/** Feeds absolute coordinates into 26.3 point and volume samplers. */
public final class WideSamplerPatch implements ClassPatch {

    private static final String HELPER = "com/farlands/g1/util/FarProjection";
    private static final String SAMPLER_CONTEXT =
        "net/minecraft/world/level/levelgen/densityfunction/SamplerContext";
    private static final String SAMPLE_VALUE_DESC = "(L" + SAMPLER_CONTEXT + ";III)F";
    private static final String VOLUME =
        "net/minecraft/world/level/levelgen/densityfunction/DensityVolume";

    private static final String BASIC_SAMPLER =
        "net/minecraft/world/level/levelgen/densityfunction/generator/NoiseFunction$Sampler";
    private static final Set<String> TARGETS = Set.of(
        BASIC_SAMPLER,
        "net/minecraft/world/level/levelgen/densityfunction/generator/NoiseFunction$ShiftedXzSampler",
        "net/minecraft/world/level/levelgen/densityfunction/generator/NoiseFunction$ShiftedXyzSampler",
        "net/minecraft/world/level/levelgen/synth/Noise",
        "net/minecraft/world/level/levelgen/synth/PerlinNoise",
        "net/minecraft/world/level/levelgen/synth/SimplexNoise",
        "net/minecraft/world/level/levelgen/synth/NoiseStack",
        "net/minecraft/world/level/levelgen/synth/SmearedPerlinNoise",
        "net/minecraft/world/level/levelgen/synth/BlendedNoise");

    @Override
    public boolean matches(String internalName) {
        return TARGETS.contains(internalName);
    }

    @Override
    public byte[] apply(byte[] original) {
        ClassNode node = new ClassNode();
        new ClassReader(original).accept(node, 0);
        boolean changed = false;
        for (MethodNode m : node.methods) {
            changed |= rewriteSampleValue(m);
            changed |= rewriteVolumeSites(m);
        }
        if (!changed) {
            return original;
        }
        ClassWriter cw = new SafeClassWriter(ClassWriter.COMPUTE_FRAMES);
        node.accept(cw);
        return cw.toByteArray();
    }

    /** Projects horizontal int arguments before a point sampler scales them. */
    private static boolean rewriteSampleValue(MethodNode m) {
        if (!"sampleValue".equals(m.name) || !SAMPLE_VALUE_DESC.equals(m.desc)) {
            return false;
        }
        boolean changed = false;
        for (AbstractInsnNode insn : m.instructions.toArray()) {
            if (insn.getOpcode() != Opcodes.I2D || !(insn.getPrevious() instanceof VarInsnNode load)
                    || load.getOpcode() != Opcodes.ILOAD) {
                continue;
            }
            String unwrap = switch (load.var) {
                case 2 -> "samplerX";
                case 4 -> "samplerZ";
                default -> null;
            };
            if (unwrap != null) {
                m.instructions.set(insn, new MethodInsnNode(Opcodes.INVOKESTATIC, HELPER, unwrap, "(I)D", false));
                changed = true;
            }
        }
        return changed;
    }

    /** Replace volume-coordinate conversions, including the permuted horizontal axis in ShiftB. */
    private static boolean rewriteVolumeSites(MethodNode m) {
        boolean changed = false;
        for (AbstractInsnNode insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
            if (!(insn instanceof MethodInsnNode mi) || insn.getOpcode() != Opcodes.INVOKEVIRTUAL
                    || !VOLUME.equals(mi.owner) || !"(I)I".equals(mi.desc)) {
                continue;
            }
            String unwrap = switch (mi.name) {
                case "blockX" -> "samplerX";
                case "blockY" -> "samplerY";
                case "blockZ" -> "samplerZ";
                default -> null;
            };
            if (unwrap == null) {
                continue;
            }
            AbstractInsnNode next = insn.getNext();
            while (next != null && next.getOpcode() < 0) {
                next = next.getNext();
            }
            if (next != null && next.getOpcode() == Opcodes.I2D) {
                m.instructions.set(next, new MethodInsnNode(Opcodes.INVOKESTATIC, HELPER, unwrap, "(I)D", false));
                changed = true;
            }
        }
        return changed;
    }

    @Override
    public String describe(String internalName) {
        return "WideSamplerPatch (P2 point and volume samplers)";
    }
}
