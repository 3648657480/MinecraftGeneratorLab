package com.farlands.g1.patch;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** Selects the fold for the current world, before either 26.3 shortcut can run. */
public final class GradientNoiseFoldPatch implements ClassPatch, Opcodes {
    private static final String TARGET = "net/minecraft/world/level/levelgen/synth/GradientNoise";
    private static final double PERIOD = 3.3554432E7;

    @Override
    public boolean matches(String internalName) {
        return TARGET.equals(internalName);
    }

    @Override
    public byte[] apply(byte[] original) {
        ClassReader reader = new ClassReader(original);
        ClassNode node = new ClassNode();
        reader.accept(node, 0);
        MethodNode wrap = find(node, "wrap", "(D)D");
        wrap.instructions.insert(legacyWrap());
        ClassWriter writer = new SafeClassWriter(ClassWriter.COMPUTE_FRAMES);
        node.accept(writer);
        return writer.toByteArray();
    }

    private static MethodNode find(ClassNode node, String name, String descriptor) {
        return node.methods.stream()
            .filter(method -> method.name.equals(name) && method.desc.equals(descriptor))
            .findFirst()
            .orElseThrow(() -> new IllegalStateException(TARGET + "." + name + descriptor + " missing"));
    }

    private static InsnList legacyWrap() {
        InsnList code = new InsnList();
        LabelNode original = new LabelNode();
        code.add(new MethodInsnNode(INVOKESTATIC, "com/farlands/g1/util/FarConfig",
            "legacyNoiseFold", "()Z", false));
        code.add(new JumpInsnNode(IFEQ, original));
        // return d - Mth.lfloor(d / PERIOD + 0.5) * PERIOD;
        code.add(new VarInsnNode(DLOAD, 0));
        code.add(new VarInsnNode(DLOAD, 0));
        code.add(new LdcInsnNode(PERIOD));
        code.add(new InsnNode(DDIV));
        code.add(new LdcInsnNode(0.5));
        code.add(new InsnNode(DADD));
        code.add(new MethodInsnNode(INVOKESTATIC, "net/minecraft/util/Mth", "lfloor", "(D)J", false));
        code.add(new InsnNode(L2D));
        code.add(new LdcInsnNode(PERIOD));
        code.add(new InsnNode(DMUL));
        code.add(new InsnNode(DSUB));
        code.add(new InsnNode(DRETURN));
        code.add(original);
        return code;
    }
}
