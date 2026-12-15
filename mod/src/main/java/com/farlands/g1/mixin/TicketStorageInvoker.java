package com.farlands.g1.mixin;

import com.mojang.datafixers.util.Pair;
import java.util.List;
import net.minecraft.server.level.Ticket;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.TicketStorage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(TicketStorage.class)
public interface TicketStorageInvoker {
    @Invoker("packTickets")
    List<Pair<ChunkPos, Ticket>> farlands$packTickets();

    @Invoker("fromPacked")
    static TicketStorage farlands$fromPacked(List<Pair<ChunkPos, Ticket>> tickets) {
        throw new AssertionError();
    }
}
