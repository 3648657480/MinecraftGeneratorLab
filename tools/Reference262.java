import java.lang.instrument.ClassFileTransformer;
import java.lang.instrument.Instrumentation;
import java.security.ProtectionDomain;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.XoroshiroRandomSource;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.levelgen.synth.BlendedNoise;
import net.minecraft.world.level.levelgen.synth.ImprovedNoise;
import net.minecraft.world.level.levelgen.synth.PerlinNoise;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;

public class Reference262 {
    private static final String TARGET = "net/minecraft/world/level/levelgen/synth/BlendedNoise";
    private static final double K0 = 0x1.7f05501b506d5p80;

    // Replace only the two widening conversions of the int X/Z API. The samplers
    // and all arithmetic after those instructions execute from the local 26.2 jar.
    public static void premain(String args, Instrumentation instrumentation) {
        instrumentation.addTransformer(new ClassFileTransformer() {
            @Override
            public byte[] transform(ClassLoader loader, String name, Class<?> redefined,
                    ProtectionDomain domain, byte[] bytes) {
                if (!TARGET.equals(name)) return null;
                ClassNode node = new ClassNode();
                new ClassReader(bytes).accept(node, 0);
                int replaced = 0;
                for (MethodNode method : node.methods) {
                    if (!method.name.equals("compute")) continue;
                    for (AbstractInsnNode insn : method.instructions.toArray()) {
                        if (insn.getOpcode() == Opcodes.I2D && insn.getPrevious() instanceof MethodInsnNode call
                                && (call.name.equals("blockX") || call.name.equals("blockZ"))) {
                            method.instructions.set(insn, new MethodInsnNode(Opcodes.INVOKESTATIC,
                                    "Reference262", "widen", "(I)D", false));
                            replaced++;
                        }
                    }
                }
                if (replaced != 2) throw new AssertionError(replaced);
                ClassWriter writer = new ClassWriter(0);
                node.accept(writer);
                System.out.println("reference262-v1: widened exactly two BlendedNoise inputs");
                return writer.toByteArray();
            }
        });
    }

    public static double widen(int selector) {
        return switch (selector) {
            case -2 -> Math.nextDown(K0);
            case -1 -> K0;
            case -3 -> Math.nextUp(K0);
            default -> selector;
        };
    }

    public static void main(String[] args) throws Exception {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        long seed = 1729L;

        BlendedNoise blend = new BlendedNoise(new XoroshiroRandomSource(seed).forkPositional()
                .fromHashOf(Identifier.withDefaultNamespace("terrain")), 0.25, 0.125, 80, 160, 8);
        var min = BlendedNoise.class.getDeclaredField("minLimitNoise");
        min.setAccessible(true);
        ImprovedNoise noise = ((PerlinNoise) min.get(blend)).getOctaveNoise(0);
        for (int[] point : new int[][] {{-2, 0}, {-1, 0}, {-3, 0}}) {
            for (int y : new int[] {-64, 64, 248, 256, 304}) {
                double x = PerlinNoise.wrap(widen(point[0]) * 171.103);
                double z = PerlinNoise.wrap(widen(point[1]) * 171.103);
                double sy = y * (684.412 * 0.125);
                double value = noise.noise(x, PerlinNoise.wrap(sy), z, (684.412 * 0.125) * 8, sy);
                double density = blend.compute(new DensityFunction.SinglePointContext(point[0], y, point[1]));
                System.out.printf("seed=%d x=%a y=%d z=%a foldX=%a foldZ=%a noise=%a blended=%a%n",
                        seed, widen(point[0]), y, widen(point[1]), x, z, value, density);
            }
        }
    }
}
