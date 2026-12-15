package com.farlands.g1.patch;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Skips biome decoration (structures/features) beyond the 27-bit section
 * domain.
 *
 * <p>At those coordinates structure placement asks {@code WorldGenRegion} for a
 * neighbour chunk that is not part of the generation region, which throws
 * "Requested chunk unavailable during world generation" and leaves the server
 * thread waiting forever. Terrain and blocks still generate; structures and
 * ores are simply absent there until W1 has wide structure placement.</p>
 */
public final class FarStructureSkipPatch implements ClassPatch {

    private static final String TARGET = "net/minecraft/world/level/chunk/ChunkGenerator";
    private static final int LIMIT = 67_108_863;

    @Override
    public boolean matches(String internalName) {
        return TARGET.equals(internalName);
    }

    @Override
    public byte[] apply(byte[] original) {
        ClassNode node = new ClassNode();
        new ClassReader(original).accept(node, 0);
        MethodNode target = null;
        for (MethodNode m : node.methods) {
            if ("applyBiomeDecoration".equals(m.name)
                && "(Lnet/minecraft/world/level/WorldGenLevel;Lnet/minecraft/world/level/chunk/ChunkAccess;Lnet/minecraft/world/level/StructureManager;)V"
                    .equals(m.desc)) {
                target = m;
                break;
            }
        }
        if (target == null) {
            return original;
        }
        LabelNode afterX = new LabelNode();
        LabelNode body = new LabelNode();
        InsnList list = new InsnList();
        for (String axis : new String[] {"x", "z"}) {
            LabelNode next = "x".equals(axis) ? afterX : body;
            list.add(new VarInsnNode(Opcodes.ALOAD, 2));
            list.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL,
                "net/minecraft/world/level/chunk/ChunkAccess", "getPos",
                "()Lnet/minecraft/world/level/ChunkPos;", false));
            list.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL,
                "net/minecraft/world/level/ChunkPos", axis, "()I", false));
            list.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "java/lang/Math", "abs", "(I)I", false));
            list.add(new LdcInsnNode(LIMIT));
            list.add(new JumpInsnNode(Opcodes.IF_ICMPLE, next));
            list.add(new InsnNode(Opcodes.RETURN));
            list.add(next);
        }
        target.instructions.insert(list);
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS | ClassWriter.COMPUTE_FRAMES) {
            @Override
            protected String getCommonSuperClass(String type1, String type2) {
                return "java/lang/Object";
            }
        };
        node.accept(writer);
        return writer.toByteArray();
    }
}
