package com.farlands.g1.window;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer;
import net.minecraft.world.level.levelgen.structure.pools.JigsawJunction;
import net.minecraft.world.level.levelgen.structure.structures.DesertPyramidPiece;
import net.minecraft.world.level.levelgen.structure.structures.OceanMonumentPieces.MonumentBuilding;

/** Structure identity is absolute. Geometry handed to generation and placement uses the current frame. */
public final class FrameStructureGeometry {
    private FrameStructureGeometry() {}

    public static StructureStart restore(StructureStart start, ChunkPos localOwner) {
        // The loader supplies the local column in which the pieces were serialized.
        ChunkPos saved = start.getChunkPos();
        if (!start.isValid() || saved.equals(localOwner)) {
            return start;
        }
        translate(start, saved, localOwner, null);
        var restored = new StructureStart(start.getStructure(), localOwner, start.getReferences(),
                new PiecesContainer(start.getPieces()));
        var previousAccess = (FrameStructureKeys.StartAccess) (Object) start;
        ((FrameStructureKeys.StartAccess) (Object) restored)
                .farlands$setMonumentSeedColumn(previousAccess.farlands$monumentSeedColumn());
        return restored;
    }

    static void prepare(FrameSwitch transaction, StructureStart start, ChunkPos newOwner) {
        translate(start, start.getChunkPos(), newOwner, transaction);
        transaction.set(start, "chunkPos", newOwner);
        transaction.set(start, "cachedBoundingBox", null);
    }

    private static void translate(StructureStart start, ChunkPos from, ChunkPos to, FrameSwitch transaction) {
        long dx = ((long) to.x() - from.x()) * SectionPos.SECTION_SIZE;
        long dz = ((long) to.z() - from.z()) * SectionPos.SECTION_SIZE;
        if ((int) dx != dx || (int) dz != dz
                || (transaction != null && (dx == Integer.MIN_VALUE || dz == Integer.MIN_VALUE))) {
            throw new ArithmeticException("[Frame] structure geometry shift outside int range: from=" + from
                    + " to=" + to + " blockDelta=(" + dx + ", " + dz + ")");
        }
        int x = (int) dx;
        int z = (int) dz;
        for (StructurePiece piece : start.getPieces()) {
            movePiece(piece, x, z, transaction);
        }
    }

    private static void movePiece(StructurePiece piece, int x, int z, FrameSwitch transaction) {
        if (transaction == null) {
            piece.move(x, 0, z);
        } else {
            int undoX = Math.negateExact(x);
            int undoZ = Math.negateExact(z);
            transaction.change(() -> piece.move(x, 0, z), () -> piece.move(undoX, 0, undoZ));
        }
        if (piece instanceof PoolElementStructurePiece pool) {
            // The vanilla move override moves the template but leaves Beardifier's junctions in place.
            List<JigsawJunction> junctions = pool.getJunctions();
            var moved = junctions.stream().map(junction -> new JigsawJunction(
                    Math.addExact(junction.getSourceX(), x), junction.getSourceGroundY(),
                    Math.addExact(junction.getSourceZ(), z), junction.getDeltaY(),
                    junction.getDestProjection())).toList();
            if (transaction == null) {
                replace(junctions, moved);
            } else {
                var original = List.copyOf(junctions);
                transaction.change(() -> replace(junctions, moved), () -> replace(junctions, original));
            }
        }
        if (piece instanceof MonumentBuilding monument) {
            @SuppressWarnings("unchecked")
            var rooms = (List<StructurePiece>) FrameSwitchGate.field(monument, "childPieces");
            for (StructurePiece room : rooms) {
                movePiece(room, x, z, transaction);
            }
        }
        // The pyramid's postProcess scratch coordinates are absent from its saved data.
        if (transaction != null && piece instanceof DesertPyramidPiece pyramid) {
            var positions = pyramid.getPotentialSuspiciousSandWorldPositions();
            var moved = positions.stream().map(pos -> pos.offset(x, 0, z)).toList();
            var original = List.copyOf(positions);
            transaction.change(() -> replace(positions, moved), () -> replace(positions, original));
            BlockPos roof = pyramid.getRandomCollapsedRoofPos();
            if (roof != BlockPos.ZERO) {
                transaction.set(pyramid, "randomCollapsedRoofPos", roof.offset(x, 0, z));
            }
        }
    }

    private static <T> void replace(List<T> target, List<T> values) {
        target.clear();
        target.addAll(values);
    }
}
