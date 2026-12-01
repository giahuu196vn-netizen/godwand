package dev.godwand.core;

import org.bukkit.Location;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.BlockDisplay;

/** Vòng tròn/quỹ đạo dựng bằng n beam, có thể nghiêng và quay (vòng ma pháp, quỹ đạo electron, vòng gió...). */
public final class RingFx {
    private final BlockDisplay[] s;
    private final Scope scope;

    public RingFx(Scope scope, int n, float width, BlockData data, Location at) {
        this.scope = scope;
        s = new BlockDisplay[n];
        Location a = at.clone();
        for (int i = 0; i < n; i++) s[i] = Fx.beam(scope, a, a.clone().add(0.05, 0, 0.05), width, data);
    }

    /**
     * @param phase góc quay trong mặt phẳng vòng; tilt nghiêng quanh trục X; yaw xoay quanh trục Y.
     * Pháp tuyến vòng = (sin yaw·sin tilt, cos tilt, cos yaw·sin tilt).
     */
    public void update(Location c, double r, double phase, double tilt, double yaw, float width, int interp) {
        int n = s.length;
        Location prev = point(c, r, phase, tilt, yaw);
        Location first = prev;
        for (int k = 1; k <= n; k++) {
            Location next = k == n ? first : point(c, r, phase + k * Util.TAU / n, tilt, yaw);
            Fx.updateBeam(s[k - 1], prev, next, width, interp);
            prev = next;
        }
    }

    /** Điểm trên vòng ở góc a (để đặt "electron"). */
    public static Location point(Location c, double r, double a, double tilt, double yaw) {
        double x = r * Math.cos(a), z = r * Math.sin(a);
        double y2 = -z * Math.sin(tilt), z2 = z * Math.cos(tilt);
        double x3 = x * Math.cos(yaw) + z2 * Math.sin(yaw), z3 = -x * Math.sin(yaw) + z2 * Math.cos(yaw);
        return c.clone().add(x3, y2, z3);
    }

    public void remove() { for (BlockDisplay d : s) if (d != null) scope.remove(d); }
}
