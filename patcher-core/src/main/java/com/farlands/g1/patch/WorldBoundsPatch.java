package com.farlands.g1.patch;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * Widens the hard horizontal world-bound used by {@code ChunkPos.isValid}.
 *
 * <p>26.3 gates {@code Level.getBlockState}/{@code getFluidState} through
 * {@code Level.isInValidBounds} -> {@code ChunkPos.isValid}, whose limit is
 * {@code ChunkPyramid.MAX_CHUNK_COORDINATE_VALUE}, computed as
 * {@code blockToSectionCoord(BlockPos.MAX_HORIZONTAL_COORDINATE) - SAFETY_MARGIN}
 * (~2,097,061 chunks / ~33.55M blocks). Beyond it every block read returns
 * {@code VOID_AIR}; at 1e8 blocks this breaks ray tracing and all interactions
 * even though chunks render and collide.</p>
 *
 * <p>This patch replaces that computation with the SectionPos 27-bit domain
 * limit (67,108,863 chunks = 1,073,741,808 blocks). Registered with the wide
 * patch set; normal-coordinate behaviour is unchanged.</p>
 */
public final class WorldBoundsPatch implements ClassPatch {

    private static final String TARGET = "net/minecraft/world/level/chunk/status/ChunkPyramid";
    private static final int NEW_MAX_CHUNK = 134_217_727; // (2^27 - 1) chunks = 2^31-1 blocks

    @Override
    public boolean matches(String internalName) {
        return TARGET.equals(internalName);
    }

    @Override
    public byte[] apply(byte[] original) {
        ClassNode node = new ClassNode();
        new ClassReader(original).accept(node, 0);
        MethodNode clinit = null;
        for (MethodNode m : node.methods) {
            if ("<clinit>".equals(m.name)) {
                clinit = m;
                break;
            }
        }
        if (clinit == null) {
            return original;
        }
        boolean changed = false;
        for (int i = 0; i < clinit.instructions.size(); i++) {
            AbstractInsnNode insn = clinit.instructions.get(i);
            if (insn instanceof FieldInsnNode field && field.getOpcode() == Opcodes.PUTSTATIC
                && "MAX_CHUNK_COORDINATE_VALUE".equals(field.name)) {
                // The value is computed by the preceding instructions:
                //   getstatic BlockPos.MAX_HORIZONTAL_COORDINATE
                //   invokestatic SectionPos.blockToSectionCoord(I)I
                //   getstatic SAFETY_MARGIN_CHUNKS
                //   isub
                // Replace the whole block with a direct constant push.
                int removed = 0;
                for (int j = i - 1; j >= 0 && removed < 4; j--, removed++) {
                    clinit.instructions.remove(clinit.instructions.get(j));
                }
                clinit.instructions.insertBefore(insn, new LdcInsnNode(NEW_MAX_CHUNK));
                changed = true;
                break;
            }
        }
        if (!changed) {
            return original;
        }
        ClassWriter writer = new ClassWriter(0);
        node.accept(writer);
        return writer.toByteArray();
    }

    @Override
    public String describe(String internalName) {
        return "WorldBoundsPatch (widen ChunkPos.isValid horizontal bound)";
    }
}
