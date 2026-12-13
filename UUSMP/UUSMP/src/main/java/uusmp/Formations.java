package uusmp;

import org.bukkit.Location;

import java.util.ArrayList;
import java.util.List;

/** Slot positions for soldier formations, relative to an anchor (player position + facing). */
public final class Formations {
    private Formations() {}

    public static final List<String> SHAPES = List.of("line", "row", "circle", "square", "triangle", "wedge", "grid", "star");

    public static List<Location> slots(String shape, int n, Location anchor) {
        double yaw = Math.toRadians(anchor.getYaw());
        double fx = -Math.sin(yaw), fz = Math.cos(yaw);   // forward
        double rx = -Math.cos(yaw), rz = -Math.sin(yaw);  // right
        List<Location> out = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            double[] p = local(shape, i, n);
            Location l = anchor.clone().add(rx * p[0] + fx * p[1], 0, rz * p[0] + fz * p[1]);
            l.setPitch(0);
            out.add(l);
        }
        return out;
    }

    // returns {sideways, forward}
    private static double[] local(String shape, int i, int n) {
        switch (shape) {
            case "row":
                return new double[]{0, 2.5 + i * 1.5};
            case "circle": {
                double r = Math.max(3, n * 0.55), ang = 2 * Math.PI * i / n;
                return new double[]{Math.cos(ang) * r, Math.sin(ang) * r};
            }
            case "square": {
                double L = Math.max(4, n * 0.6), half = L / 2, p = (double) i / n * 4 * L;
                int side = (int) (p / L) % 4;
                double off = p - Math.floor(p / L) * L;
                switch (side) {
                    case 0: return new double[]{-half + off, half};
                    case 1: return new double[]{half, half - off};
                    case 2: return new double[]{half - off, -half};
                    default: return new double[]{-half, -half + off};
                }
            }
            case "triangle": {
                int rows = 0, c = 0;
                while (c < n) { rows++; c += rows; }
                int row = 0, start = 0;
                while (i >= start + row + 1) { start += row + 1; row++; }
                int idx = i - start;
                return new double[]{(idx - row / 2.0) * 1.6, 2 + (rows - 1 - row) * 1.6};
            }
            case "wedge": {
                int k = (i + 1) / 2;
                double side = (i % 2 == 0) ? 1 : -1;
                return new double[]{side * k * 1.4, 3 - k * 1.4};
            }
            case "grid": {
                int cols = (int) Math.ceil(Math.sqrt(n));
                return new double[]{(i % cols - (cols - 1) / 2.0) * 1.7, 3 + (i / cols) * 1.7};
            }
            case "star": {
                double R = Math.max(4, n * 0.5), p = (double) i / n * 10;
                int seg = (int) p;
                double t = p - seg;
                double[] a = starVertex(seg % 10, R), b = starVertex((seg + 1) % 10, R);
                return new double[]{a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t};
            }
            default: // line
                return new double[]{(i - (n - 1) / 2.0) * 1.6, 3};
        }
    }

    private static double[] starVertex(int k, double R) {
        double ang = -Math.PI / 2 + k * Math.PI / 5;
        double rad = (k % 2 == 0) ? R : R * 0.4;
        return new double[]{Math.cos(ang) * rad, -Math.sin(ang) * rad};
    }
}
