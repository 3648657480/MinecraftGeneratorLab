package com.farlands.g1.patch;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

/** Selects the fold once per JVM, before either 26.3 shortcut can run. */
public final class GradientNoiseFoldPatch implements ClassPatch, Opcodes {
    private static final String TARGET = "net/minecraft/world/level/levelgen/synth/GradientNoise";
    private static final String LEGACY = "farlands$mc262Fold";
    private static final String PROPERTY = "farlands.noise.fold";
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
        MethodNode initializer = find(node, "<clinit>", "()V");
        node.fields.add(new FieldNode(ACC_PRIVATE | ACC_STATIC | ACC_FINAL, LEGACY, "Z", null, null));
        initializer.instructions.insert(selectMode());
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

    private static InsnList selectMode() {
        InsnList code = new InsnList();
        LabelNode legacy = new LabelNode();
        LabelNode selected = new LabelNode();
        code.add(new LdcInsnNode(PROPERTY));
        code.add(new LdcInsnNode("mc263"));
        code.add(new MethodInsnNode(INVOKESTATIC, "java/lang/System", "getProperty",
            "(Ljava/lang/String;Ljava/lang/String;)Ljava/lang/String;", false));
        code.add(new InsnNode(DUP));
        code.add(new LdcInsnNode("mc262"));
        code.add(new MethodInsnNode(INVOKEVIRTUAL, "java/lang/String", "equals", "(Ljava/lang/Object;)Z", false));
        code.add(new JumpInsnNode(IFNE, legacy));
        code.add(new LdcInsnNode("mc263"));
        code.add(new MethodInsnNode(INVOKEVIRTUAL, "java/lang/String", "equals", "(Ljava/lang/Object;)Z", false));
        code.add(new JumpInsnNode(IFNE, selected));
        code.add(new TypeInsnNode(NEW, "java/lang/IllegalArgumentException"));
        code.add(new InsnNode(DUP));
        code.add(new LdcInsnNode(PROPERTY + " must be mc263 or mc262"));
        code.add(new MethodInsnNode(INVOKESPECIAL, "java/lang/IllegalArgumentException", "<init>",
            "(Ljava/lang/String;)V", false));
        code.add(new InsnNode(ATHROW));
        code.add(legacy);
        code.add(new InsnNode(POP));
        code.add(new InsnNode(ICONST_1));
        code.add(new FieldInsnNode(PUTSTATIC, TARGET, LEGACY, "Z"));
        code.add(selected);
        return code;
    }

    private static InsnList legacyWrap() {
        InsnList code = new InsnList();
        LabelNode original = new LabelNode();
        code.add(new FieldInsnNode(GETSTATIC, TARGET, LEGACY, "Z"));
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
