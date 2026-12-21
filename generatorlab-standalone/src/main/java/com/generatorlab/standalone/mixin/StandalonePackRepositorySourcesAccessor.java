package com.generatorlab.standalone.mixin;

import java.util.Set;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.server.packs.repository.RepositorySource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(PackRepository.class)
public interface StandalonePackRepositorySourcesAccessor {
    @Accessor("sources")
    Set<RepositorySource> glab$sources();

    @Mutable
    @Accessor("sources")
    void glab$setSources(Set<RepositorySource> sources);
}
