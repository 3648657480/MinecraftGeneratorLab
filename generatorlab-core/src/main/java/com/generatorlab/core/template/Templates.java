package com.generatorlab.core.template;

import com.generatorlab.core.GeneratorLabException;
import com.generatorlab.core.Precision;
import com.generatorlab.core.doc.GeneratorDocument;
import com.google.gson.JsonObject;
import java.util.List;

/** Built-in templates shipped with GeneratorLab v1. */
public final class Templates {
    private static final ParameterSpec SEED_SALT = ParameterSpec.integer("seedSalt", "种子盐 (seedSalt)", 0,
            Integer.MIN_VALUE, Integer.MAX_VALUE,
            "与 SamplePoint.seed() 异或后再初始化 Perlin 噪声。", "");
    private static final ParameterSpec OCTAVES = ParameterSpec.integer("octaves", "八度数 (octaves)", 4,
            1, 16, "fBm 的八度层数。", "");
    private static final ParameterSpec PERSISTENCE = ParameterSpec.decimal("persistence", "持续度 (persistence)",
            0.5, 0.01, 1.0, "每个八度的振幅倍率。", "");
    private static final ParameterSpec LACUNARITY = ParameterSpec.decimal("lacunarity", "间隙度 (lacunarity)",
            2.0, 1.0, 4.0, "每个八度的频率倍率。", "");
    private static final ParameterSpec FREQUENCY = ParameterSpec.decimal("frequency", "水平频率 (frequency)",
            1.0 / 128.0, 1.0e-6, 2.0, "x/z 坐标的倍率；越小地形越宽。", "1/block");
    private static final ParameterSpec BASE_HEIGHT = ParameterSpec.decimal("baseHeight",
            "基准高度 (baseHeight)", 64.0, -512.0, 1024.0, "没有噪声时的密度零点高度。", "block");
    private static final ParameterSpec AMPLITUDE = ParameterSpec.decimal("amplitude", "振幅 (amplitude)",
            16.0, 0.0, 512.0, "噪声对高度/密度的贡献幅度。", "block");

    private static final List<TemplateDefinition> ALL = List.of(
            heightfieldFbm(),
            islandFbm3d(),
            mountainRidged());
    private static final java.util.Map<String, TemplateDefinition> BY_ID = buildIndex();

    private Templates() {
    }

    private static java.util.Map<String, TemplateDefinition> buildIndex() {
        java.util.Map<String, TemplateDefinition> map = new java.util.LinkedHashMap<>();
        for (TemplateDefinition definition : ALL) {
            map.put(definition.id(), definition);
        }
        return java.util.Collections.unmodifiableMap(map);
    }

    public static List<TemplateDefinition> all() {
        return ALL;
    }

    public static TemplateDefinition get(String id) {
        TemplateDefinition definition = BY_ID.get(id);
        if (definition == null) {
            throw new GeneratorLabException("unknown template '" + id + "'");
        }
        return definition;
    }

    public static GeneratorDocument materialize(TemplateInstance instance) {
        TemplateInstanceCodec.toJson(instance);
        return get(instance.templateId()).materialize(instance);
    }

    public static TemplateInstance instantiate(String templateId, String id, String name, String description,
            JsonObject overrides) {
        TemplateInstance instance = get(templateId).instantiate(id, name, description, overrides);
        // Re-parse through the strict instance codec so id/name/template rules are enforced too.
        return TemplateInstanceCodec.parse(TemplateInstanceCodec.pretty(instance));
    }

    public static TemplateInstance instantiate(String templateId, String id, String name, String description,
            JsonObject overrides, Precision precision) {
        TemplateInstance instance = get(templateId).instantiate(id, name, description, overrides, precision);
        return TemplateInstanceCodec.parse(TemplateInstanceCodec.pretty(instance));
    }

    private static TemplateDefinition heightfieldFbm() {
        List<ParameterSpec> params = List.of(SEED_SALT, BASE_HEIGHT, AMPLITUDE, FREQUENCY, OCTAVES,
                PERSISTENCE, LACUNARITY);
        return new TemplateDefinition("heightfield.fbm", 1, "分形高度场 (heightfield fBm)", "2D heightfield",
                "用三维 Perlin 噪声在固定 y=0 平面采样的 fBm 高度场：密度 = baseHeight + amplitude * fBm(x,z) - y。",
                params,
                (className, p, precision) -> precision == Precision.EXACT ? exactHeightfield(className, p) : """
                        package generatorlab.generated;

                        import com.generatorlab.api.DensityGenerator;
                        import com.generatorlab.api.SamplePoint;
                        import com.generatorlab.api.noise.PerlinNoise;
                        import java.util.concurrent.ConcurrentHashMap;

                        public final class %s implements DensityGenerator {
                            private final ConcurrentHashMap<Long, PerlinNoise> noises = new ConcurrentHashMap<>();

                            private PerlinNoise noise(long seed) {
                                return noises.computeIfAbsent(seed, s -> new PerlinNoise(s ^ (%dL)));
                            }

                            @Override
                            public float density(SamplePoint p) {
                                PerlinNoise n = noise(p.seed());
                                double hills = n.fbm(p.xd() * %s, 0.0, p.zd() * %s, %d, %s, %s);
                                return (float) ((%s + %s * hills) - p.yd());
                            }
                        }
                        """.formatted(className, p.i("seedSalt"), TemplateDefinition.num(p.d("frequency")),
                        TemplateDefinition.num(p.d("frequency")), p.i("octaves"),
                        TemplateDefinition.num(p.d("persistence")), TemplateDefinition.num(p.d("lacunarity")),
                        TemplateDefinition.num(p.d("baseHeight")), TemplateDefinition.num(p.d("amplitude"))));
    }

    private static TemplateDefinition islandFbm3d() {
        List<ParameterSpec> params = List.of(
                SEED_SALT,
                ParameterSpec.decimal("centerY", "中心高度 (centerY)", 64.0, -512.0, 1024.0,
                        "垂直密度为零的中心高度。", "block"),
                ParameterSpec.decimal("amplitude", "振幅 (amplitude)", 1.0, 0.0, 64.0,
                        "三维噪声对密度的贡献幅度。", ""),
                ParameterSpec.decimal("frequencyXZ", "水平频率 (frequencyXZ)", 1.0 / 64.0, 1.0e-6, 2.0,
                        "x/z 坐标的倍率。", "1/block"),
                ParameterSpec.decimal("frequencyY", "垂直频率 (frequencyY)", 1.0 / 48.0, 1.0e-6, 2.0,
                        "y 坐标的倍率。", "1/block"),
                ParameterSpec.decimal("verticalFalloff", "垂直衰减 (verticalFalloff)", 0.05, 0.0, 1.0,
                        "密度随 |y - centerY| 衰减的速率。", "1/block"),
                OCTAVES, PERSISTENCE, LACUNARITY);
        return new TemplateDefinition("island.fbm3d", 1, "三维密度场 (island fBm3D)", "3D density",
                "三维 fBm 加上垂直衰减：密度 = amplitude * fBm(x,y,z) - verticalFalloff * (y - centerY)。",
                params,
                (className, p, precision) -> precision == Precision.EXACT ? exactIsland(className, p) : """
                        package generatorlab.generated;

                        import com.generatorlab.api.DensityGenerator;
                        import com.generatorlab.api.SamplePoint;
                        import com.generatorlab.api.noise.PerlinNoise;
                        import java.util.concurrent.ConcurrentHashMap;

                        public final class %s implements DensityGenerator {
                            private final ConcurrentHashMap<Long, PerlinNoise> noises = new ConcurrentHashMap<>();

                            private PerlinNoise noise(long seed) {
                                return noises.computeIfAbsent(seed, s -> new PerlinNoise(s ^ (%dL)));
                            }

                            @Override
                            public float density(SamplePoint p) {
                                PerlinNoise n = noise(p.seed());
                                double x = p.xd(), y = p.yd(), z = p.zd();
                                double v = n.fbm(x * %s, y * %s, z * %s, %d, %s, %s);
                                return (float) (%s * v - %s * (y - %s));
                            }
                        }
                        """.formatted(className, p.i("seedSalt"), TemplateDefinition.num(p.d("frequencyXZ")),
                        TemplateDefinition.num(p.d("frequencyY")), TemplateDefinition.num(p.d("frequencyXZ")),
                        p.i("octaves"), TemplateDefinition.num(p.d("persistence")),
                        TemplateDefinition.num(p.d("lacunarity")), TemplateDefinition.num(p.d("amplitude")),
                        TemplateDefinition.num(p.d("verticalFalloff")), TemplateDefinition.num(p.d("centerY"))));
    }

    private static TemplateDefinition mountainRidged() {
        List<ParameterSpec> params = List.of(SEED_SALT, BASE_HEIGHT, AMPLITUDE, FREQUENCY, OCTAVES,
                PERSISTENCE, LACUNARITY);
        return new TemplateDefinition("mountain.ridged", 1, "脊状山脉 (mountain ridged)", "2D heightfield",
                "脊状分形高度场：密度 = baseHeight + amplitude * ridged(x,z) - y；ridged 的每个八度为 (1-|noise|)^2。",
                params,
                (className, p, precision) -> precision == Precision.EXACT ? exactMountain(className, p) : """
                        package generatorlab.generated;

                        import com.generatorlab.api.DensityGenerator;
                        import com.generatorlab.api.SamplePoint;
                        import com.generatorlab.api.noise.PerlinNoise;
                        import java.util.concurrent.ConcurrentHashMap;

                        public final class %s implements DensityGenerator {
                            private final ConcurrentHashMap<Long, PerlinNoise> noises = new ConcurrentHashMap<>();

                            private PerlinNoise noise(long seed) {
                                return noises.computeIfAbsent(seed, s -> new PerlinNoise(s ^ (%dL)));
                            }

                            @Override
                            public float density(SamplePoint p) {
                                PerlinNoise n = noise(p.seed());
                                double ridge = n.ridged(p.xd() * %s, 0.0, p.zd() * %s, %d, %s, %s);
                                return (float) ((%s + %s * ridge) - p.yd());
                            }
                        }
                        """.formatted(className, p.i("seedSalt"), TemplateDefinition.num(p.d("frequency")),
                        TemplateDefinition.num(p.d("frequency")), p.i("octaves"),
                        TemplateDefinition.num(p.d("persistence")), TemplateDefinition.num(p.d("lacunarity")),
                        TemplateDefinition.num(p.d("baseHeight")), TemplateDefinition.num(p.d("amplitude"))));
    }

    private static String exactHeightfield(String className, TemplateDefinition.Params p) {
        return """
                package generatorlab.generated;

                import com.generatorlab.api.DensityGenerator;
                import com.generatorlab.api.SamplePoint;
                import com.generatorlab.api.exact.ExactGradientNoise;
                import com.generatorlab.api.exact.ExactMath;
                import java.math.BigDecimal;
                import java.util.concurrent.ConcurrentHashMap;

                public final class %s implements DensityGenerator {
                    private final ConcurrentHashMap<Long, ExactGradientNoise> noises = new ConcurrentHashMap<>();

                    private ExactGradientNoise noise(long seed) {
                        return noises.computeIfAbsent(seed, s -> new ExactGradientNoise(s ^ (%dL)));
                    }

                    @Override
                    public float density(SamplePoint p) {
                        ExactGradientNoise n = noise(p.seed());
                        BigDecimal freq = new BigDecimal("%s");
                        BigDecimal x = new BigDecimal(p.x()).multiply(freq);
                        BigDecimal z = new BigDecimal(p.z()).multiply(freq);
                        BigDecimal h = n.fbm(x, BigDecimal.ZERO, z, %d, new BigDecimal("%s"), new BigDecimal("%s"));
                        BigDecimal surface = ExactMath.add(new BigDecimal("%s"), ExactMath.mul(new BigDecimal("%s"), h));
                        return ExactMath.toDensity(ExactMath.sub(surface, new BigDecimal(p.y())));
                    }
                }
                """.formatted(className, p.i("seedSalt"), TemplateDefinition.num(p.d("frequency")), p.i("octaves"),
                TemplateDefinition.num(p.d("persistence")), TemplateDefinition.num(p.d("lacunarity")),
                TemplateDefinition.num(p.d("baseHeight")), TemplateDefinition.num(p.d("amplitude")));
    }

    private static String exactIsland(String className, TemplateDefinition.Params p) {
        return """
                package generatorlab.generated;

                import com.generatorlab.api.DensityGenerator;
                import com.generatorlab.api.SamplePoint;
                import com.generatorlab.api.exact.ExactGradientNoise;
                import com.generatorlab.api.exact.ExactMath;
                import java.math.BigDecimal;
                import java.util.concurrent.ConcurrentHashMap;

                public final class %s implements DensityGenerator {
                    private final ConcurrentHashMap<Long, ExactGradientNoise> noises = new ConcurrentHashMap<>();

                    private ExactGradientNoise noise(long seed) {
                        return noises.computeIfAbsent(seed, s -> new ExactGradientNoise(s ^ (%dL)));
                    }

                    @Override
                    public float density(SamplePoint p) {
                        ExactGradientNoise n = noise(p.seed());
                        BigDecimal x = new BigDecimal(p.x()).multiply(new BigDecimal("%s"));
                        BigDecimal y = new BigDecimal(p.y()).multiply(new BigDecimal("%s"));
                        BigDecimal z = new BigDecimal(p.z()).multiply(new BigDecimal("%s"));
                        BigDecimal v = n.fbm(x, y, z, %d, new BigDecimal("%s"), new BigDecimal("%s"));
                        BigDecimal absY = new BigDecimal(p.y());
                        BigDecimal vertical = ExactMath.mul(new BigDecimal("%s"),
                                ExactMath.sub(absY, new BigDecimal("%s")));
                        return ExactMath.toDensity(ExactMath.sub(ExactMath.mul(new BigDecimal("%s"), v), vertical));
                    }
                }
                """.formatted(className, p.i("seedSalt"), TemplateDefinition.num(p.d("frequencyXZ")),
                TemplateDefinition.num(p.d("frequencyY")), TemplateDefinition.num(p.d("frequencyXZ")),
                p.i("octaves"), TemplateDefinition.num(p.d("persistence")), TemplateDefinition.num(p.d("lacunarity")),
                TemplateDefinition.num(p.d("verticalFalloff")), TemplateDefinition.num(p.d("centerY")),
                TemplateDefinition.num(p.d("amplitude")));
    }

    private static String exactMountain(String className, TemplateDefinition.Params p) {
        return """
                package generatorlab.generated;

                import com.generatorlab.api.DensityGenerator;
                import com.generatorlab.api.SamplePoint;
                import com.generatorlab.api.exact.ExactGradientNoise;
                import com.generatorlab.api.exact.ExactMath;
                import java.math.BigDecimal;
                import java.util.concurrent.ConcurrentHashMap;

                public final class %s implements DensityGenerator {
                    private final ConcurrentHashMap<Long, ExactGradientNoise> noises = new ConcurrentHashMap<>();

                    private ExactGradientNoise noise(long seed) {
                        return noises.computeIfAbsent(seed, s -> new ExactGradientNoise(s ^ (%dL)));
                    }

                    @Override
                    public float density(SamplePoint p) {
                        ExactGradientNoise n = noise(p.seed());
                        BigDecimal freq = new BigDecimal("%s");
                        BigDecimal x = new BigDecimal(p.x()).multiply(freq);
                        BigDecimal z = new BigDecimal(p.z()).multiply(freq);
                        BigDecimal ridge = n.ridged(x, BigDecimal.ZERO, z, %d, new BigDecimal("%s"), new BigDecimal("%s"));
                        BigDecimal surface = ExactMath.add(new BigDecimal("%s"), ExactMath.mul(new BigDecimal("%s"), ridge));
                        return ExactMath.toDensity(ExactMath.sub(surface, new BigDecimal(p.y())));
                    }
                }
                """.formatted(className, p.i("seedSalt"), TemplateDefinition.num(p.d("frequency")), p.i("octaves"),
                TemplateDefinition.num(p.d("persistence")), TemplateDefinition.num(p.d("lacunarity")),
                TemplateDefinition.num(p.d("baseHeight")), TemplateDefinition.num(p.d("amplitude")));
    }
}
