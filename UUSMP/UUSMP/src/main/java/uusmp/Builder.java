package uusmp;

import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.ArrayDeque;

/** Queues block placements and applies them a few thousand per tick so big builds don't lag the server. */
final class Builder {
    private record Op(int x, int y, int z, Material m) {}

    private final UUSMP plugin;
    private final World w;
    private final ArrayDeque<Op> ops = new ArrayDeque<>();

    Builder(UUSMP plugin, World w) { this.plugin = plugin; this.w = w; }

    void set(int x, int y, int z, Material m) { ops.add(new Op(x, y, z, m)); }

    void fill(int x1, int y1, int z1, int x2, int y2, int z2, Material m) {
        for (int x = Math.min(x1, x2); x <= Math.max(x1, x2); x++)
            for (int y = Math.min(y1, y2); y <= Math.max(y1, y2); y++)
                for (int z = Math.min(z1, z2); z <= Math.max(z1, z2); z++)
                    set(x, y, z, m);
    }

    /** Hollow box: solid shell, air inside. */
    void box(int x1, int y1, int z1, int x2, int y2, int z2, Material wall) {
        fill(x1, y1, z1, x2, y2, z2, wall);
        fill(x1 + 1, y1 + 1, z1 + 1, x2 - 1, y2 - 1, z2 - 1, Material.AIR);
    }

    /** Solid disc/cylinder. */
    void cyl(int cx, int y1, int y2, int cz, double r, Material m) {
        int ri = (int) Math.ceil(r);
        for (int dx = -ri; dx <= ri; dx++)
            for (int dz = -ri; dz <= ri; dz++)
                if (dx * dx + dz * dz <= r * r)
                    for (int y = y1; y <= y2; y++) set(cx + dx, y, cz + dz, m);
    }

    /** Thin circular wall. */
    void ring(int cx, int y1, int y2, int cz, double r, Material m) {
        int ri = (int) Math.ceil(r) + 1;
        for (int dx = -ri; dx <= ri; dx++)
            for (int dz = -ri; dz <= ri; dz++)
                if (Math.abs(Math.sqrt(dx * dx + dz * dz) - r) <= 0.6)
                    for (int y = y1; y <= y2; y++) set(cx + dx, y, cz + dz, m);
    }

    /** Stack of shrinking discs (a cone roof). */
    void cone(int cx, int yBase, int cz, int r, Material a, Material b) {
        for (int i = 0; i <= r; i++) cyl(cx, yBase + i, yBase + i, cz, r - i, i % 2 == 0 ? a : b);
    }

    void run(Runnable done) {
        new BukkitRunnable() {
            @Override public void run() {
                int n = 0;
                while (!ops.isEmpty() && n < 4000) {
                    Op o = ops.poll();
                    w.getBlockAt(o.x(), o.y(), o.z()).setType(o.m(), false);
                    n++;
                }
                if (ops.isEmpty()) {
                    cancel();
                    if (done != null) done.run();
                }
            }
        }.runTaskTimer(plugin, 1L, 1L);
    }
}
