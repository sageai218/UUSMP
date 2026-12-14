package uusmp;

import org.bukkit.Material;
import org.bukkit.generator.ChunkGenerator;
import org.bukkit.generator.WorldInfo;
import org.bukkit.util.noise.SimplexOctaveGenerator;

import java.util.Random;

/**
 * Normal rolling hills until |x| or |z| reaches start-distance (default 12,550,000),
 * then the terrain breaks into stretched, sheer Far Lands curtains.
 * (Vanilla removed the real Far Lands in 1.18, so this recreates them.)
 */
public class FarlandsGenerator extends ChunkGenerator {
    private final double start;
    private SimplexOctaveGenerator gen;

    public FarlandsGenerator(double start) { this.start = start; }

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
                int h = Math.max(minY + 5, Math.min(maxY - 2, height(g, wx, wz)));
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
        double hn = 68 + g.noise(wx, wz, 2.0, 0.5, true) * 22;
        double m = Math.max(Math.abs((double) wx), Math.abs((double) wz));
        if (m < start) return (int) hn;
        double w = Math.min(1.0, (m - start) / 200.0);               // ramps in over 200 blocks
        double far = g.noise(wx * 6.0, wz * 0.05, 2.0, 0.5, true);  // stretched = curtains
        double hf = 150 + far * 140;
        return (int) (hn * (1 - w) + hf * w);
    }
}
