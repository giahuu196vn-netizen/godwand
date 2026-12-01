package dev.godwand.core;

import org.bukkit.Location;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.BlockDisplay;

/** Vòng sóng xung kích nở ra (đa giác các beam), mỏng dần và tan. Dùng chung cho mọi kỹ năng. */
public final class Shockwave {
    private final Scope scope;
    private final Location c;
    private final BlockDisplay[] segs;
    private final double maxR;
    private final int life;
    private final float width;
    private int age;

    public Shockwave(Scope scope, Location c, double maxR, int life, float width, BlockData data, int segments) {
        this.scope = scope; this.c = c.clone(); this.maxR = maxR; this.life = Math.max(2, life); this.width = width;
        this.segs = new BlockDisplay[segments];
        Location a = c.clone().add(0, 0.12, 0);
        for (int i = 0; i < segments; i++) segs[i] = Fx.beam(scope, a, a.clone().add(0.05, 0, 0.05), width, data);
    }

    /** @return true khi đã tan. */
    public boolean tick() {
        age++;
        double t = Math.min(1, age / (double) life);
        double r = maxR * Util.easeOut(t);
        float w = (float) (width * (1 - t) + 0.03);
        int n = segs.length;
        for (int i = 0; i < n; i++) {
            double a0 = i * Util.TAU / n, a1 = (i + 1) * Util.TAU / n;
            Location p0 = c.clone().add(Math.cos(a0) * r, 0.12, Math.sin(a0) * r);
            Location p1 = c.clone().add(Math.cos(a1) * r, 0.12, Math.sin(a1) * r);
            Fx.updateBeam(segs[i], p0, p1, w, 1);
        }
        return age >= life;
    }

    public void remove() { for (BlockDisplay d : segs) if (d != null) scope.remove(d); }
}
