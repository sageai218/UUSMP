package uusmp;

import org.bukkit.Material;
import org.bukkit.block.Biome;
import org.bukkit.generator.BiomeProvider;
import org.bukkit.generator.ChunkGenerator;
import org.bukkit.generator.WorldInfo;
import org.bukkit.util.noise.SimplexOctaveGenerator;

import java.util.List;
import java.util.Random;

/**
 * A sealed, dark cavern world: black stone ground, lava seas, a deepslate ceiling and a flat
 * clearing around 0,0 where the Forge stands. Uses the Soul Sand Valley biome for the blue fog.
 */
public class UnderworldGenerator extends ChunkGenerator {
    public static final int FLOOR = 60;      // forge ground level
    public static final int LAVA = 40;       // lava sea level

    private SimplexOctaveGenerator floor, ceil, mat;

    private synchronized void init(long seed) {
        if (floor != null) return;
        floor = new SimplexOctaveGenerator(new Random(seed), 5); floor.setScale(0.012);
        ceil = new SimplexOctaveGenerator(new Random(seed + 1), 4); ceil.setScale(0.02);
        mat = new SimplexOctaveGenerator(new Random(seed + 2), 3); mat.setScale(0.05);
    }

    @Override
    public void generateNoise(WorldInfo info, Random random, int cx, int cz, ChunkData d) {
        init(info.getSeed());
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                int wx = cx * 16 + x, wz = cz * 16 + z;
                double dist = Math.sqrt((double) wx * wx + (double) wz * wz);
                int h = (int) (52 + floor.noise(wx, wz, 2.0, 0.5, true) * 24);
                double s = dist <= 32 ? 1 : dist >= 56 ? 0 : 1 - (dist - 32) / 24.0;   // flat clearing for the forge
                h = (int) Math.round(h * (1 - s) + FLOOR * s);
                int ceilY = (int) (108 + ceil.noise(wx, wz, 2.0, 0.5, true) * 10);

                double m = mat.noise(wx, wz, 2.0, 0.5, true);
                Material top = (h >= LAVA - 1 && h <= LAVA + 1) ? Material.MAGMA_BLOCK
                        : m > 0.35 ? Material.SOUL_SOIL : m < -0.35 ? Material.BASALT : Material.BLACKSTONE;

                d.setBlock(x, 0, z, Material.BEDROCK);
                d.setRegion(x, 1, z, x + 1, h - 2, z + 1, Material.DEEPSLATE);
                d.setRegion(x, h - 2, z, x + 1, h, z + 1, Material.BLACKSTONE);
                d.setBlock(x, h, z, top);
                if (h < LAVA) d.setRegion(x, h + 1, z, x + 1, LAVA + 1, z + 1, Material.LAVA);
                d.setRegion(x, ceilY, z, x + 1, 127, z + 1, Material.DEEPSLATE);
                d.setBlock(x, 127, z, Material.BEDROCK);
            }
        }
    }

    @Override
    public BiomeProvider getDefaultBiomeProvider(WorldInfo worldInfo) {
        return new BiomeProvider() {
            @Override public Biome getBiome(WorldInfo info, int x, int y, int z) { return Biome.SOUL_SAND_VALLEY; }
            @Override public List<Biome> getBiomes(WorldInfo info) { return List.of(Biome.SOUL_SAND_VALLEY); }
        };
    }
}
