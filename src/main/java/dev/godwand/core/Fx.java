package dev.godwand.core;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Vector;
import org.bukkit.entity.TextDisplay;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Helper dựng BlockDisplay / TextDisplay / beam / hạt. */
public final class Fx {
    private static final Display.Brightness FULL = new Display.Brightness(15, 15);

    public static final String TAG = "godwand_fx";

    private Fx() {}

    /** Transformation sao cho vị trí entity = TÂM khối (BlockDisplay mặc định neo ở góc). */
    public static Transformation centered(Vector3f scale, Quaternionf rot) {
        Vector3f tr = new Vector3f(scale).mul(-0.5f).rotate(rot);
        return new Transformation(tr, rot, new Vector3f(scale), new Quaternionf());
    }

    public static void animate(Display d, Transformation t, int ticks) {
        d.setInterpolationDelay(0);
        d.setInterpolationDuration(ticks);
        d.setTransformation(t);
    }

    public static BlockDisplay block(Scope s, Location center, BlockData data, float sx, float sy, float sz,
                                     Quaternionf rot, int teleportTicks) {
        if (!s.canSpawn()) return null;
        BlockDisplay d = center.getWorld().spawn(center, BlockDisplay.class, e -> {
            e.setBlock(data);
            e.setPersistent(false);
            e.addScoreboardTag(TAG);
            e.setViewRange(2.5f);
            e.setTeleportDuration(teleportTicks);
            e.setTransformation(centered(new Vector3f(sx, sy, sz), rot));
        });
        return s.add(d);
    }

    public static BlockDisplay bright(BlockDisplay d) {
        if (d != null) d.setBrightness(FULL);
        return d;
    }

    /** Hộp (không xoay) có tâm tại c, kích thước sx,sy,sz. */
    public static void box(BlockDisplay d, Location c, float sx, float sy, float sz, int interp) {
        if (d == null) return;
        d.teleport(c);
        animate(d, centered(new Vector3f(sx, sy, sz), new Quaternionf()), interp);
    }

    /** Hộp quay quanh trục Y (để dựng cột tròn từ nhiều lăng trụ xoay lệch nhau). */
    public static void boxYaw(BlockDisplay d, Location c, float sx, float sy, float sz, float yaw, int interp) {
        if (d == null || !d.isValid()) return;
        d.teleport(c);
        animate(d, centered(new Vector3f(sx, sy, sz), new Quaternionf().rotateY(yaw)), interp);
    }

    private static Transformation beamTransform(Location a, Location b, float w) {
        Vector3f dir = new Vector3f((float) (b.getX() - a.getX()), (float) (b.getY() - a.getY()), (float) (b.getZ() - a.getZ()));
        float len = dir.length();
        if (len < 1e-4f) { len = 1e-4f; dir.set(0, 1, 0); } else dir.div(len);
        Quaternionf q = new Quaternionf().rotationTo(0, 0, 1, dir.x, dir.y, dir.z);
        return centered(new Vector3f(w, w, len), q);
    }

    private static Location mid(Location a, Location b) {
        return new Location(a.getWorld(), (a.getX() + b.getX()) / 2, (a.getY() + b.getY()) / 2, (a.getZ() + b.getZ()) / 2);
    }

    /** Tia sáng nối a->b bằng 1 BlockDisplay kéo dài/xoay. */
    public static BlockDisplay beam(Scope s, Location a, Location b, float w, BlockData data) {
        if (!s.canSpawn()) return null;
        Transformation t = beamTransform(a, b, w);
        BlockDisplay d = a.getWorld().spawn(mid(a, b), BlockDisplay.class, e -> {
            e.setBlock(data);
            e.setPersistent(false);
            e.addScoreboardTag(TAG);
            e.setViewRange(4f);
            e.setTeleportDuration(1);
            e.setBrightness(FULL);
            e.setTransformation(t);
        });
        return s.add(d);
    }

    public static void updateBeam(BlockDisplay d, Location a, Location b, float w, int interp) {
        if (d == null || !d.isValid()) return;
        d.teleport(mid(a, b));
        animate(d, beamTransform(a, b, w), interp);
    }

    /** Chữ nằm phẳng trên mặt đất (rune). */
    public static TextDisplay flatText(Scope s, Location l, String text, TextColor color, float scale, float yaw) {
        if (!s.canSpawn()) return null;
        Quaternionf q = new Quaternionf().rotateY(yaw).rotateX((float) (-Math.PI / 2));
        TextDisplay d = l.getWorld().spawn(l, TextDisplay.class, e -> {
            e.text(Component.text(text, color).decorate(TextDecoration.BOLD));
            e.setBillboard(Display.Billboard.FIXED);
            e.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
            e.setPersistent(false);
            e.addScoreboardTag(TAG);
            e.setViewRange(3f);
            e.setBrightness(FULL);
            e.setTeleportDuration(1);
            e.setTransformation(new Transformation(new Vector3f(), q, new Vector3f(scale), new Quaternionf()));
        });
        return s.add(d);
    }

    public static void rotateFlatText(TextDisplay d, Location l, float scale, float yaw) {
        if (d == null || !d.isValid()) return;
        d.teleport(l);
        Quaternionf q = new Quaternionf().rotateY(yaw).rotateX((float) (-Math.PI / 2));
        animate(d, new Transformation(new Vector3f(), q, new Vector3f(scale), new Quaternionf()), 2);
    }

    public static void dust(Location l, int r, int g, int b, float size, int count, double spread) {
        l.getWorld().spawnParticle(Particle.DUST, l, count, spread, spread, spread, 0,
                new Particle.DustOptions(Color.fromRGB(r, g, b), size), true);
    }

    /** Hạt chuyển màu from -> to (đẹp hơn dust đơn sắc). */
    public static void dustT(Location l, Color from, Color to, float size, int count, double spread) {
        l.getWorld().spawnParticle(Particle.DUST_COLOR_TRANSITION, l, count, spread, spread, spread, 0,
                new Particle.DustTransition(from, to, size), true);
    }

    /** Tia sét gấp khúc a -> b bằng hạt. */
    public static void bolt(Location a, Location b, int segs, double jitter, Color c1, Color c2) {
        World w = a.getWorld();
        double dx = (b.getX() - a.getX()) / segs, dy = (b.getY() - a.getY()) / segs, dz = (b.getZ() - a.getZ()) / segs;
        double px = a.getX(), py = a.getY(), pz = a.getZ();
        for (int i = 1; i <= segs; i++) {
            double nx = a.getX() + dx * i + (i == segs ? 0 : (Math.random() - .5) * jitter);
            double ny = a.getY() + dy * i + (i == segs ? 0 : (Math.random() - .5) * jitter);
            double nz = a.getZ() + dz * i + (i == segs ? 0 : (Math.random() - .5) * jitter);
            for (int k = 0; k < 4; k++) {
                double t = k / 4.0;
                Location p = new Location(w, px + (nx - px) * t, py + (ny - py) * t, pz + (nz - pz) * t);
                w.spawnParticle(Particle.DUST_COLOR_TRANSITION, p, 1, 0, 0, 0, 0, new Particle.DustTransition(c1, c2, 1.3f), true);
            }
            if (i % 2 == 0) w.spawnParticle(Particle.ELECTRIC_SPARK, new Location(w, nx, ny, nz), 1, .05, .05, .05, 0.02, null, true);
            px = nx; py = ny; pz = nz;
        }
    }

    /** Chữ luôn quay về phía người nhìn (billboard). */
    public static TextDisplay billboardText(Scope s, Location l, String text, TextColor color, float scale) {
        if (!s.canSpawn()) return null;
        TextDisplay d = l.getWorld().spawn(l, TextDisplay.class, e -> {
            e.text(Component.text(text, color).decorate(TextDecoration.BOLD));
            e.setBillboard(Display.Billboard.CENTER);
            e.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
            e.setPersistent(false);
            e.addScoreboardTag(TAG);
            e.setViewRange(4f);
            e.setBrightness(FULL);
            e.setTeleportDuration(1);
            e.setTransformation(new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(scale), new Quaternionf()));
        });
        return s.add(d);
    }

    /** ItemDisplay (vd kiếm vàng khổng lồ). */
    public static ItemDisplay item(Scope s, Location l, ItemStack stack, float scale, int teleportTicks) {
        if (!s.canSpawn()) return null;
        ItemDisplay d = l.getWorld().spawn(l, ItemDisplay.class, e -> {
            e.setItemStack(stack);
            e.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.FIXED);
            e.setPersistent(false);
            e.addScoreboardTag(TAG);
            e.setViewRange(4f);
            e.setBrightness(FULL);
            e.setTeleportDuration(teleportTicks);
            e.setTransformation(new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(scale), new Quaternionf()));
        });
        return s.add(d);
    }

    /** Đặt + quay item sao cho mũi (hướng chéo 45 độ của sprite kiếm) chỉ theo dir. */
    public static void aimItem(ItemDisplay d, Location at, Vector dir, float scale, int interp) {
        if (d == null || !d.isValid()) return;
        Vector3f v = new Vector3f((float) dir.getX(), (float) dir.getY(), (float) dir.getZ());
        if (v.lengthSquared() < 1e-6f) return;
        v.normalize();
        d.teleport(at);
        Quaternionf q = new Quaternionf().rotationTo(0.70710677f, 0.70710677f, 0f, v.x, v.y, v.z);
        animate(d, new Transformation(new Vector3f(), q, new Vector3f(scale), new Quaternionf()), interp);
    }

    /** Khối lập phương xoay tự do quanh tâm c (để dựng quả cầu năng lượng từ vài khối xoay lệch nhau). */
    public static void cube(BlockDisplay d, Location c, float size, float rx, float ry, float rz, int interp) {
        if (d == null || !d.isValid()) return;
        d.teleport(c);
        animate(d, centered(new Vector3f(size, size, size), new Quaternionf().rotateXYZ(rx, ry, rz)), interp);
    }

    public static void puff(World w, Location l, Particle p, int count, double spread, double speed) {
        w.spawnParticle(p, l, count, spread, spread, spread, speed, null, true);
    }
}
