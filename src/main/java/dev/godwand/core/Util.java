package dev.godwand.core;

import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

public final class Util {
    public static final double TAU = Math.PI * 2;
    private static final Map<Integer, List<Vector>> SPHERES = new HashMap<>();

    private Util() {}

    public static double clamp(double v, double a, double b) { return Math.max(a, Math.min(b, v)); }
    public static double lerp(double a, double b, double t) { return a + (b - a) * t; }
    public static double easeOut(double t) { t = clamp(t, 0, 1); return 1 - Math.pow(1 - t, 3); }
    public static double easeIn(double t) { t = clamp(t, 0, 1); return t * t * t; }
    public static double rnd() { return ThreadLocalRandom.current().nextDouble(); }
    public static double rnd(double a, double b) { return a + (b - a) * rnd(); }

    /** Điểm phân bố đều trên mặt cầu đơn vị (Fibonacci). Được cache. */
    public static List<Vector> sphere(int n) {
        return SPHERES.computeIfAbsent(n, k -> {
            List<Vector> out = new ArrayList<>(k);
            double golden = Math.PI * (3 - Math.sqrt(5));
            for (int i = 0; i < k; i++) {
                double y = 1 - (i / (double) Math.max(1, k - 1)) * 2;
                double r = Math.sqrt(Math.max(0, 1 - y * y));
                double th = golden * i;
                out.add(new Vector(Math.cos(th) * r, y, Math.sin(th) * r));
            }
            return out;
        });
    }
}
