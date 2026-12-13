import com.farlands.g1.worldgen.LegacyBlendedSampler;
import com.farlands.g1.util.FarConfig;
import java.lang.instrument.ClassFileTransformer;
import java.lang.instrument.Instrumentation;
import java.nio.file.Path;
import java.security.ProtectionDomain;
import net.minecraft.world.level.levelgen.XoroshiroRandomSource;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.levelgen.synth.BlendedNoise;
import net.minecraft.world.level.levelgen.synth.GradientNoise;
import com.farlands.g1.mixin.GradientNoiseSamplingAccessor;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;

public class Candidate263 {
    private static final String TARGET = "net/minecraft/world/level/levelgen/synth/GradientNoise";
    private static final double K0 = 0x1.7f05501b506d5p80;

    public static void premain(String args, Instrumentation instrumentation) {
        instrumentation.addTransformer(new ClassFileTransformer() {
            @Override
            public byte[] transform(ClassLoader loader, String name, Class<?> redefined,
                    ProtectionDomain domain, byte[] bytes) {
                if (!TARGET.equals(name)) return null;
                ClassNode node = new ClassNode();
                new ClassReader(bytes).accept(node, 0);
                node.interfaces.add("com/farlands/g1/mixin/GradientNoiseSamplingAccessor");
                for (String field : new String[] {"perms", "offsetX", "offsetY", "offsetZ"}) {
                    String descriptor = field.equals("perms") ? "[B" : "D";
                    String getter = field.equals("perms") ? "permutations" : field;
                    MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC, "farlands$" + getter,
                            "()" + descriptor, null, null);
                    m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
                    m.instructions.add(new FieldInsnNode(Opcodes.GETFIELD, TARGET, field, descriptor));
                    m.instructions.add(new InsnNode(field.equals("perms") ? Opcodes.ARETURN : Opcodes.DRETURN));
                    node.methods.add(m);
                }
                ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
                node.accept(writer);
                return writer.toByteArray();
            }
        });
    }

    public static void main(String[] args) throws Exception {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        FarConfig.load(Path.of("."));
        var sample = LegacyBlendedSampler.class.getDeclaredMethod("sampleDouble", double.class, double.class, double.class);
        sample.setAccessible(true);
        var sampleOctave = LegacyBlendedSampler.Octave.class.getDeclaredMethod("sample",
                double.class, double.class, double.class, double.class, double.class);
        sampleOctave.setAccessible(true);
        var wrap = GradientNoise.class.getDeclaredMethod("wrap", double.class);
        wrap.setAccessible(true);
        long seed = 1729L;
        var noise = new BlendedNoise(0.25, 0.125, 80, 160, 8);
        var octaves = noise.createFbmSet(new XoroshiroRandomSource(seed).forkPositional()
                .fromHashOf(Identifier.withDefaultNamespace("terrain")));
        var blend = LegacyBlendedSampler.wrap(null, noise, octaves);
        var octave = new LegacyBlendedSampler.Octave(
                (GradientNoiseSamplingAccessor) octaves.minLimitNoise().getLayer(0));
        for (double[] point : new double[][] {{Math.nextDown(K0), 0}, {K0, 0}, {Math.nextUp(K0), 0}}) {
            for (int y : new int[] {-64, 64, 248, 256, 304}) {
                double x = (double) wrap.invoke(null, point[0] * 171.103);
                double z = (double) wrap.invoke(null, point[1] * 171.103);
                double sy = y * (684.412 * 0.125);
                double value = (double) sampleOctave.invoke(octave, x, (double) wrap.invoke(null, sy),
                        z, (684.412 * 0.125) * 8, sy);
                double density = (double) sample.invoke(blend, point[0], (double)y, point[1]);
                System.out.printf("seed=%d x=%a y=%d z=%a foldX=%a foldZ=%a noise=%a blended=%a%n",
                        seed, point[0], y, point[1], x, z, value, density);
            }
        }
    }
}
