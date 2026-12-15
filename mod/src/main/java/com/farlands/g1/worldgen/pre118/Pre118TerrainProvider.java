package com.farlands.g1.worldgen.pre118;

import com.farlands.g1.util.FarConfig;
import com.farlands.g1.util.GenerationCoordinateProbe;
import com.farlands.g1.window.FrameCoordinates.AbsoluteChunk;
import java.math.BigInteger;
import java.util.Arrays;
import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.sheep.Sheep;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.CocoaBlock;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.HugeMushroomBlock;
import net.minecraft.world.level.block.CarvedPumpkinBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.entity.BlockEntityTypes;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;

/** Translates 1.12.2 terrain and biome IDs into a local 26.3 chunk. */
public final class Pre118TerrainProvider {
    private static final Block[] LOGS = {Blocks.OAK_LOG, Blocks.SPRUCE_LOG, Blocks.BIRCH_LOG,
            Blocks.JUNGLE_LOG, Blocks.ACACIA_LOG, Blocks.DARK_OAK_LOG};
    private static final Block[] LEAVES = {Blocks.OAK_LEAVES, Blocks.SPRUCE_LEAVES, Blocks.BIRCH_LEAVES,
            Blocks.JUNGLE_LEAVES, Blocks.ACACIA_LEAVES, Blocks.DARK_OAK_LEAVES};
    private static final Block[] DOUBLE_PLANTS = {Blocks.SUNFLOWER, Blocks.LILAC, Blocks.TALL_GRASS,
            Blocks.LARGE_FERN, Blocks.ROSE_BUSH, Blocks.PEONY};

    private static final Block[] FLOWERS = {Blocks.POPPY, Blocks.BLUE_ORCHID, Blocks.ALLIUM,
            Blocks.AZURE_BLUET, Blocks.RED_TULIP, Blocks.ORANGE_TULIP, Blocks.WHITE_TULIP,
            Blocks.PINK_TULIP, Blocks.OXEYE_DAISY};

    private Pre118TerrainProvider() {}

    public static int seaLevel() {
        return Release112Terrain.SEA_LEVEL;
    }

    public static boolean applies(ServerLevel level, ChunkGenerator generator, ChunkAccess chunk) {
        return FarConfig.pre118Noise() && level.dimension().equals(Level.OVERWORLD)
                && generator instanceof NoiseBasedChunkGenerator && !chunk.isUpgrading();
    }

    public static void fillBiomes(long seed, AbsoluteChunk absolute, ChunkAccess chunk,
            HolderLookup<Biome> biomes) {
        int[] ids = new Release112Biomes(seed).quartBiomes(absolute.x(), absolute.z());
        var palette = Arrays.stream(ids).mapToObj(Pre118TerrainProvider::biomeKey)
                .map(biomes::getOrThrow).toList();
        chunk.fillBiomesFromNoise((x, y, z) -> palette.get((x & 3) + (z & 3) * 4));
        chunk.markUnsaved();
    }

    public static ChunkAccess fillTerrain(long seed, AbsoluteChunk absolute, ChunkAccess chunk, BigInteger originY) {
        if (!intersects(chunk, originY)) return chunk;
        int offsetY = originY.intValueExact();
        boolean exact = FarConfig.exactPre118Terrain();
        var terrain = new Release112Terrain(seed, false, exact).carvedChunk(absolute.x(), absolute.z());
        if (GenerationCoordinateProbe.active()) {
            System.out.println("[FarLands] pre118-exact-terrain-v1 enabled=" + exact);
            System.out.printf("[FarLands] pre118-carvers-v2 seed=%d absolute=(%s,%s) local=(%d,%d) biomes=%s%n",
                    seed, absolute.x(), absolute.z(), chunk.getPos().x(), chunk.getPos().z(),
                    Arrays.toString(terrain.biomes()));
            System.out.flush();
        }
        int minY = Math.max(0, chunk.getMinY() + offsetY);
        int maxY = Math.min(Release112Terrain.HEIGHT, chunk.getMaxY() + offsetY + 1);
        for (int y = minY; y < maxY; y++) {
            var section = chunk.getSection(chunk.getSectionIndex(y - offsetY));
            for (int z = 0; z < 16; z++) {
                for (int x = 0; x < 16; x++) {
                    int state = terrain.blocks()[x + z * 16][y];
                    if (state != Release112Terrain.AIR) {
                        section.setBlockState(x, y & 15, z, blockState(state));
                    }
                }
            }
        }
        Heightmap.primeHeightmaps(chunk, EnumSet.of(Heightmap.Types.OCEAN_FLOOR_WG,
                Heightmap.Types.WORLD_SURFACE_WG));
        chunk.markUnsaved();
        return chunk;
    }

    private static boolean intersects(ChunkAccess chunk, BigInteger originY) {
        return originY.compareTo(BigInteger.valueOf(-(long) chunk.getMaxY())) >= 0
                && originY.compareTo(BigInteger.valueOf(Release112Terrain.HEIGHT - 1L - chunk.getMinY())) <= 0;
    }

    public static void decorate(ServerLevel level, AbsoluteChunk absolute, ChunkAccess chunk, BigInteger originY) {
        if (!intersects(chunk, originY)) return;
        int offsetY = originY.intValueExact();
        long seed = level.getSeed();
        int baseX = chunk.getPos().x() << 4, baseZ = chunk.getPos().z() << 4;
        Release112Population.decorate(seed, absolute.x(), absolute.z(), Release112FossilTemplates::get,
                new Release112Population.Target() {
            private boolean withinBuildHeight(int y) {
                return y >= 0 && y < Release112Terrain.HEIGHT && chunk.isInsideBuildHeight(y - offsetY);
            }

            private BlockPos pos(int x, int y, int z) {
                return new BlockPos(baseX + x, y - offsetY, baseZ + z);
            }

            @Override
            public void set(int x, int y, int z, int legacy) {
                if (!withinBuildHeight(y)) return;
                BlockPos pos = pos(x, y, z);
                BlockState state = blockState(legacy);
                BlockState previous = chunk.setBlockState(pos, state, Block.UPDATE_NONE);
                if (previous != null && previous.hasBlockEntity() && previous.getBlock() != state.getBlock()) {
                    chunk.removeBlockEntity(pos);
                }
                if (state.is(Blocks.SNOW) || previous != null && previous.is(Blocks.SNOW)) {
                    BlockPos below = pos.below();
                    BlockState support = chunk.getBlockState(below);
                    if (support.hasProperty(BlockStateProperties.SNOWY)) {
                        chunk.setBlockState(below, support.setValue(BlockStateProperties.SNOWY, state.is(Blocks.SNOW)),
                                Block.UPDATE_NONE);
                    }
                }
            }

            @Override
            public void chest(int x, int y, int z, int legacy, long lootSeed) {
                if (!withinBuildHeight(y)) return;
                set(x, y, z, legacy);
                BlockPos pos = pos(x, y, z);
                var chest = BlockEntityTypes.CHEST.create(pos, chunk.getBlockState(pos));
                chest.setLootTable(BuiltInLootTables.SIMPLE_DUNGEON);
                chest.setLootTableSeed(lootSeed);
                chunk.setBlockEntity(chest);
            }

            @Override
            public void spawner(int x, int y, int z, int mob) {
                if (!withinBuildHeight(y)) return;
                set(x, y, z, Release112Dungeons.SPAWNER);
                BlockPos pos = pos(x, y, z);
                var spawner = BlockEntityTypes.MOB_SPAWNER.create(pos, chunk.getBlockState(pos));
                EntityType<?> type = switch (mob) {
                    case 0 -> EntityTypes.SKELETON;
                    case 3 -> EntityTypes.SPIDER;
                    default -> EntityTypes.ZOMBIE;
                };
                spawner.setEntityId(type, RandomSource.create(0));
                chunk.setBlockEntity(spawner);
            }

            @Override
            public void spawn(Release112Spawns.Mob mob, int x, int y, int z, float yaw, int woolColor) {
                if (FarConfig.generationOptions().disabledEntitySpawn()) {
                    return;
                }
                if (!withinBuildHeight(y)) return;
                EntityType<?> type = switch (mob) {
                    case SHEEP -> EntityTypes.SHEEP;
                    case PIG -> EntityTypes.PIG;
                    case CHICKEN -> EntityTypes.CHICKEN;
                    case COW -> EntityTypes.COW;
                    case HORSE -> EntityTypes.HORSE;
                    case DONKEY -> EntityTypes.DONKEY;
                    case LLAMA -> EntityTypes.LLAMA;
                    case WOLF -> EntityTypes.WOLF;
                    case RABBIT -> EntityTypes.RABBIT;
                    case POLAR_BEAR -> EntityTypes.POLAR_BEAR;
                    case MOOSHROOM -> EntityTypes.MOOSHROOM;
                    case PARROT -> EntityTypes.PARROT;
                };
                var entity = type.create(level, EntitySpawnReason.CHUNK_GENERATION);
                if (entity == null) return;
                if (entity instanceof Sheep sheep) sheep.setColor(DyeColor.byId(woolColor));
                entity.snapTo(baseX + x + 0.5, y - offsetY, baseZ + z + 0.5, yaw, 0.0f);
                chunk.addEntity(entity);
                if (GenerationCoordinateProbe.ENABLED) {
                    System.out.printf("[FarLands] pre118-spawn-v1 absoluteChunk=(%s,%s) offset=(%d,%d,%d) mob=%s%n",
                            absolute.x(), absolute.z(), x, y, z, mob);
                }
            }
        });
        chunk.markUnsaved();
        if (GenerationCoordinateProbe.ENABLED) {
            System.out.printf("[FarLands] pre118-population-v5 seed=%d absolute=(%s,%s) local=(%d,%d)%n",
                    seed, absolute.x(), absolute.z(), chunk.getPos().x(), chunk.getPos().z());
            System.out.flush();
        }
    }

    private static BlockState blockState(int legacy) {
        int meta = legacy >>> 12;
        int id = legacy & 0xfff;
        return switch (id) {
            case Release112Dungeons.CHEST -> Blocks.CHEST.defaultBlockState()
                    .setValue(ChestBlock.FACING, Direction.from3DDataValue(meta));
            case Release112Trees.LOG, Release112Trees.LOG2 -> LOGS[(meta & 3) + (id == Release112Trees.LOG2 ? 4 : 0)]
                    .defaultBlockState().setValue(RotatedPillarBlock.AXIS, switch (meta & 12) {
                        case 4 -> Direction.Axis.X;
                        case 8 -> Direction.Axis.Z;
                        default -> Direction.Axis.Y;
                    });
            case Release112Trees.LEAVES, Release112Trees.LEAVES2 ->
                    LEAVES[(meta & 3) + (id == Release112Trees.LEAVES2 ? 4 : 0)].defaultBlockState();
            case Release112Trees.VINE -> Blocks.VINE.defaultBlockState()
                    .setValue(VineBlock.SOUTH, (meta & 1) != 0)
                    .setValue(VineBlock.WEST, (meta & 2) != 0)
                    .setValue(VineBlock.NORTH, (meta & 4) != 0)
                    .setValue(VineBlock.EAST, (meta & 8) != 0);
            case Release112Trees.COCOA -> Blocks.COCOA.defaultBlockState()
                    .setValue(CocoaBlock.FACING, Direction.from2DDataValue(meta & 3))
                    .setValue(CocoaBlock.AGE, meta >> 2);
            case Release112BiomePrefix.DOUBLE_PLANT -> DOUBLE_PLANTS[meta & 7].defaultBlockState()
                    .setValue(DoublePlantBlock.HALF, (meta & 8) == 0 ? DoubleBlockHalf.LOWER : DoubleBlockHalf.UPPER);
            case Release112BiomePrefix.BROWN_MUSHROOM, Release112BiomePrefix.RED_MUSHROOM -> mushroomState(id, meta);
            case Release112Flora.FLOWER -> FLOWERS[meta].defaultBlockState();
            case Release112Flora.PUMPKIN -> Blocks.CARVED_PUMPKIN.defaultBlockState()
                    .setValue(CarvedPumpkinBlock.FACING, Direction.from2DDataValue(meta));
            case Release112Flora.FLOWING_WATER -> Blocks.WATER.defaultBlockState().setValue(LiquidBlock.LEVEL, meta);
            case Release112Flora.FLOWING_LAVA -> Blocks.LAVA.defaultBlockState().setValue(LiquidBlock.LEVEL, meta);
            case 44 -> Blocks.SANDSTONE_SLAB.defaultBlockState()
                    .setValue(net.minecraft.world.level.block.SlabBlock.TYPE, SlabType.BOTTOM);
            case Release112BiomeSuffix.BONE_BLOCK -> Blocks.BONE_BLOCK.defaultBlockState()
                    .setValue(RotatedPillarBlock.AXIS, switch (meta) {
                        case 4 -> Direction.Axis.X;
                        case 8 -> Direction.Axis.Z;
                        default -> Direction.Axis.Y;
                    });
            default -> terrainBlock(id, meta, legacy).defaultBlockState();
        };
    }

    private static BlockState mushroomState(int id, int meta) {
        if (meta == 10) return Blocks.MUSHROOM_STEM.defaultBlockState()
                .setValue(HugeMushroomBlock.UP, false).setValue(HugeMushroomBlock.DOWN, false);
        Block block = id == Release112BiomePrefix.BROWN_MUSHROOM ? Blocks.BROWN_MUSHROOM_BLOCK : Blocks.RED_MUSHROOM_BLOCK;
        return block.defaultBlockState()
                .setValue(HugeMushroomBlock.NORTH, meta <= 3)
                .setValue(HugeMushroomBlock.SOUTH, meta >= 7)
                .setValue(HugeMushroomBlock.WEST, meta % 3 == 1)
                .setValue(HugeMushroomBlock.EAST, meta % 3 == 0)
                .setValue(HugeMushroomBlock.DOWN, false);
    }

    private static Block terrainBlock(int id, int meta, int legacy) {
        return switch (id) {
            case Release112Terrain.AIR -> Blocks.AIR;
            case 1 -> switch (legacy) {
                case Release112Ores.GRANITE -> Blocks.GRANITE;
                case Release112Ores.DIORITE -> Blocks.DIORITE;
                case Release112Ores.ANDESITE -> Blocks.ANDESITE;
                default -> Blocks.STONE;
            };
            case 2 -> Blocks.GRASS_BLOCK;
            case 3 -> switch (meta) {
                case 1 -> Blocks.COARSE_DIRT;
                case 2 -> Blocks.PODZOL;
                default -> Blocks.DIRT;
            };
            case Release112Dungeons.COBBLESTONE -> Blocks.COBBLESTONE;
            case 7 -> Blocks.BEDROCK;
            case 9 -> Blocks.WATER;
            case Release112Carvers.LAVA -> Blocks.LAVA;
            case 12 -> meta == 1 ? Blocks.RED_SAND : Blocks.SAND;
            case 13 -> Blocks.GRAVEL;
            case Release112Ores.GOLD -> Blocks.GOLD_ORE;
            case Release112Ores.IRON -> Blocks.IRON_ORE;
            case Release112Ores.COAL -> Blocks.COAL_ORE;
            case Release112Ores.LAPIS -> Blocks.LAPIS_ORE;
            case 24 -> Blocks.SANDSTONE;
            case Release112Weather.SNOW_LAYER -> Blocks.SNOW;
            case Release112Dungeons.MOSSY_COBBLESTONE -> Blocks.MOSSY_COBBLESTONE;
            case Release112Dungeons.SPAWNER -> Blocks.SPAWNER;
            case Release112Ores.DIAMOND -> Blocks.DIAMOND_ORE;
            case Release112Ores.REDSTONE -> Blocks.REDSTONE_ORE;
            case Release112Lakes.ICE -> Blocks.ICE;
            case 80 -> Blocks.SNOW_BLOCK;
            case Release112GroundPatches.CLAY -> Blocks.CLAY;
            case 110 -> Blocks.MYCELIUM;
            case Release112Flora.GRASS -> meta == 2 ? Blocks.FERN : Blocks.SHORT_GRASS;
            case Release112Flora.DEAD_BUSH -> Blocks.DEAD_BUSH;
            case Release112Flora.DANDELION -> Blocks.DANDELION;
            case Release112Flora.BROWN_MUSHROOM -> Blocks.BROWN_MUSHROOM;
            case Release112Flora.RED_MUSHROOM -> Blocks.RED_MUSHROOM;
            case Release112Flora.CACTUS -> Blocks.CACTUS;
            case Release112Flora.REEDS -> Blocks.SUGAR_CANE;
            case Release112Flora.LILY_PAD -> Blocks.LILY_PAD;
            case Release112Ores.EMERALD -> Blocks.EMERALD_ORE;
            case Release112BiomeSuffix.INFESTED_STONE -> Blocks.INFESTED_STONE;
            case Release112BiomeSuffix.MELON -> Blocks.MELON;
            case 159 -> Blocks.DYED_TERRACOTTA.pick(DyeColor.byId(meta));
            case 172 -> Blocks.TERRACOTTA;
            case Release112BiomePrefix.PACKED_ICE -> Blocks.PACKED_ICE;
            case 179 -> Blocks.RED_SANDSTONE;
            default -> throw new IllegalArgumentException("Unknown 1.12.2 terrain block " + legacy);
        };
    }

    private static ResourceKey<Biome> biomeKey(int id) {
        // Merge retired hills and mutated variants into their closest surviving biome.
        return switch (id) {
            case 0 -> Biomes.OCEAN;
            case 1 -> Biomes.PLAINS;
            case 2, 17, 130 -> Biomes.DESERT;
            case 3, 20 -> Biomes.WINDSWEPT_HILLS;
            case 4, 18 -> Biomes.FOREST;
            case 5, 19, 133 -> Biomes.TAIGA;
            case 6, 134 -> Biomes.SWAMP;
            case 7 -> Biomes.RIVER;
            case 10 -> Biomes.FROZEN_OCEAN;
            case 11 -> Biomes.FROZEN_RIVER;
            case 12, 13 -> Biomes.SNOWY_PLAINS;
            case 14, 15 -> Biomes.MUSHROOM_FIELDS;
            case 16 -> Biomes.BEACH;
            case 21, 22, 149 -> Biomes.JUNGLE;
            case 23, 151 -> Biomes.SPARSE_JUNGLE;
            case 24 -> Biomes.DEEP_OCEAN;
            case 25 -> Biomes.STONY_SHORE;
            case 26 -> Biomes.SNOWY_BEACH;
            case 27, 28 -> Biomes.BIRCH_FOREST;
            case 29, 157 -> Biomes.DARK_FOREST;
            case 30, 31, 158 -> Biomes.SNOWY_TAIGA;
            case 32, 33 -> Biomes.OLD_GROWTH_PINE_TAIGA;
            case 34 -> Biomes.WINDSWEPT_FOREST;
            case 35 -> Biomes.SAVANNA;
            case 36 -> Biomes.SAVANNA_PLATEAU;
            case 37, 39, 167 -> Biomes.BADLANDS;
            case 38, 166 -> Biomes.WOODED_BADLANDS;
            case 129 -> Biomes.SUNFLOWER_PLAINS;
            case 131, 162 -> Biomes.WINDSWEPT_GRAVELLY_HILLS;
            case 132 -> Biomes.FLOWER_FOREST;
            case 140 -> Biomes.ICE_SPIKES;
            case 155, 156 -> Biomes.OLD_GROWTH_BIRCH_FOREST;
            case 160, 161 -> Biomes.OLD_GROWTH_SPRUCE_TAIGA;
            case 163, 164 -> Biomes.WINDSWEPT_SAVANNA;
            case 165 -> Biomes.ERODED_BADLANDS;
            default -> throw new IllegalArgumentException("Unknown 1.12.2 overworld biome " + id);
        };
    }
}
