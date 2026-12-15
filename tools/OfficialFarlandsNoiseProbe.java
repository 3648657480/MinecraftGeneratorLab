import net.minecraft.SharedConstants;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.synth.GradientNoise;
import net.minecraft.world.level.levelgen.synth.SmearedPerlinNoise;

// Direct double inputs from the k0 experiment. This probe has no chunk or world.
class OfficialFarlandsNoiseProbe {
    public static void main(String[] args) throws Exception {
        var wrap = GradientNoise.class.getDeclaredMethod("wrap", double.class);
        wrap.setAccessible(true);
        var noise = new SmearedPerlinNoise(new LegacyRandomSource(1729), 1.0);
        System.out.printf("official-farlands-noise-v1 DEBUG_ENABLED=%s DEBUG_ENABLE_FARLANDS=%s%n",
                SharedConstants.DEBUG_ENABLED, SharedConstants.DEBUG_ENABLE_FARLANDS);
        for (double x : new double[]{1.8e24 / 32, 1.808764368955220493860864e24 / 32}) {
            System.out.printf("input=%a wrapped=%a noise(y=64,z=0)=%a%n",
                    x, wrap.invoke(null, x), noise.get(x, 64, 0));
        }
    }
}
