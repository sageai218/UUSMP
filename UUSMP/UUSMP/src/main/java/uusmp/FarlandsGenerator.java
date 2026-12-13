package uusmp;

import org.bukkit.Material;
import org.bukkit.generator.ChunkGenerator;
import org.bukkit.generator.WorldInfo;
import org.bukkit.util.noise.SimplexOctaveGenerator;

import java.util.Random;

/**
 * Fake "Far Lands". Vanilla removed the real ones in 1.18, so this world starts as gentle hills
 * and gets more broken the farther you walk from 0,0 - sheer stretched curtains of terrain.
 */
public class FarlandsGenerator extends ChunkGenerator {
    private SimplexOctaveGenerator gen;

    private synchronized SimplexOctaveGenerator gen(long seed) {
        if (gen == null) {
            gen = new SimplexOctaveGenerator(new Random(seed), 6);
            gen.setScale(0.005);
        }
        return gen;
    }

    @Override
    public void generateNoise(WorldInfo info, Random random, int cx, int cz, ChunkData data) {
        SimplexOctaveGenerator g = gen(info.getSeed());
        int minY = data.getMinHeight(), maxY = data.getMaxHeight();
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                int wx = cx * 16 + x, wz = cz * 16 + z;
                int h = height(g, wx, wz);
                h = Math.max(minY + 5, Math.min(maxY - 2, h));
                data.setBlock(x, minY, z, Material.BEDROCK);
                data.setRegion(x, minY + 1, z, x + 1, h - 3, z + 1, Material.STONE);
                boolean underwater = h < 62;
                data.setRegion(x, h - 3, z, x + 1, h, z + 1, underwater ? Material.SAND : Material.DIRT);
                data.setBlock(x, h, z, underwater ? Material.SAND : Material.GRASS_BLOCK);
                if (underwater) data.setRegion(x, h + 1, z, x + 1, 63, z + 1, Material.WATER);
            }
        }
    }

    private int height(SimplexOctaveGenerator g, int wx, int wz) {
        double d = Math.sqrt((double) wx * wx + (double) wz * wz);
        double w = Math.min(1.0, d / 4000.0);                       // 0 = normal, 1 = full farlands
        double normal = g.noise(wx, wz, 2.0, 0.5, true);            // gentle hills
        double far = g.noise(wx * 6.0, wz * 0.05, 2.0, 0.5, true);  // heavily stretched = streaks/curtains
        double hn = 68 + normal * 22;
        double hf = 150 + far * 140;
        return (int) (hn * (1 - w) + hf * w);
    }
}
