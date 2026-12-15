package com.farlands.g1.window.storage;

import com.farlands.g1.window.FrameCoordinates;
import com.farlands.g1.window.FrameCoordinates.AbsoluteChunk;
import com.mojang.datafixers.util.Either;
import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.math.BigInteger;
import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.server.level.Ticket;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.TicketStorage;
import net.minecraft.world.level.saveddata.SavedDataType;

public final class FrameTicketStorage {
    private static final Codec<BigInteger> INTEGER = Codec.either(Codec.LONG, Codec.STRING)
            .comapFlatMap(value -> value.map(number -> DataResult.success(BigInteger.valueOf(number)), number -> {
                try {
                    return DataResult.success(new BigInteger(number));
                } catch (NumberFormatException cause) {
                    return DataResult.error(() -> "Invalid absolute coordinate: " + number);
                }
            }), number -> number.bitLength() <= 63
                    ? Either.left(number.longValueExact()) : Either.right(number.toString()));

    private static final Codec<AbsoluteChunk> WIDE_POSITION = RecordCodecBuilder.create(instance ->
            instance.group(INTEGER.fieldOf("x").forGetter(AbsoluteChunk::x),
                    INTEGER.fieldOf("z").forGetter(AbsoluteChunk::z)).apply(instance, AbsoluteChunk::new));

    // Preserve vanilla [int, int] entries and give wider coordinates an unambiguous form.
    private static final Codec<AbsoluteChunk> POSITION = Codec.either(ChunkPos.CODEC, WIDE_POSITION)
            .xmap(value -> value.map(pos -> new AbsoluteChunk(pos.x(), pos.z()), Function.identity()),
                    pos -> pos.x().bitLength() <= 31 && pos.z().bitLength() <= 31
                            ? Either.left(new ChunkPos(pos.x().intValueExact(), pos.z().intValueExact()))
                            : Either.right(pos));

    private static final Codec<List<Pair<AbsoluteChunk, Ticket>>> PACKED = Codec.mapPair(
            POSITION.fieldOf("chunk_pos"), Ticket.CODEC).codec().listOf()
            .optionalFieldOf("tickets", List.of()).codec();

    private FrameTicketStorage() {}

    public static SavedDataType<TicketStorage> type(Supplier<FrameCoordinates> frame,
            Function<TicketStorage, List<Pair<ChunkPos, Ticket>>> pack,
            Function<List<Pair<ChunkPos, Ticket>>, TicketStorage> unpack) {
        var vanilla = TicketStorage.TYPE;
        Codec<TicketStorage> codec = new Codec<>() {
            @Override
            public <T> DataResult<Pair<TicketStorage, T>> decode(DynamicOps<T> ops, T input) {
                var current = frame.get();
                if (current.isIdentity()) {
                    return vanilla.codec().decode(ops, input);
                }
                return PACKED.decode(ops, input).map(result ->
                        result.mapFirst(absolute -> unpack.apply(toLocal(current, absolute))));
            }

            @Override
            public <T> DataResult<T> encode(TicketStorage storage, DynamicOps<T> ops, T prefix) {
                var current = frame.get();
                if (current.isIdentity()) {
                    return vanilla.codec().encode(storage, ops, prefix);
                }
                return PACKED.encode(toAbsolute(current, pack.apply(storage)), ops, prefix);
            }
        };
        return new SavedDataType<>(vanilla.id(), vanilla.constructor(), codec, vanilla.dataFixType());
    }

    private static List<Pair<AbsoluteChunk, Ticket>> toAbsolute(FrameCoordinates frame,
            List<Pair<ChunkPos, Ticket>> local) {
        return local.stream().map(entry -> {
            var pos = entry.getFirst();
            return Pair.of(frame.absoluteChunk(pos.x(), pos.z()), entry.getSecond());
        }).toList();
    }

    private static List<Pair<ChunkPos, Ticket>> toLocal(FrameCoordinates frame,
            List<Pair<AbsoluteChunk, Ticket>> absolute) {
        return absolute.stream().map(entry -> {
            var pos = entry.getFirst();
            var local = new ChunkPos(frame.localChunkX(pos.x()), frame.localChunkZ(pos.z()));
            return Pair.of(local, entry.getSecond());
        }).toList();
    }
}
