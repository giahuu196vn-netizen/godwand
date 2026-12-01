package dev.godwand.skill;

import dev.godwand.GodWandPlugin;
import dev.godwand.core.Fx;
import dev.godwand.core.Util;
import dev.godwand.wand.SkillId;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import java.util.*;

/**
 * Spatial Path: vòng gió xoắn quanh người chơi, tự đục hầm xuyên đồi phía trước và dựng cầu qua khoảng trống.
 * Bật/tắt bằng chuột phải. Block đục/đặt được hoàn trả dần phía sau (nếu restore-terrain).
 */
public final class SpatialPathRun extends SkillRun {

    private final int duration = i("duration-ticks", 240);
    private final double maxDist = d("max-distance", 140);
    private final double step = d("step-distance", 1.0);
    private final int reach = i("reach", 7), halfW = i("half-width", 1), height = i("height", 3), bridgeLen = i("bridge-length", 6);
    private final int restoreDelay = i("restore-delay-ticks", 100);
    private final boolean restore = b("restore-terrain", true), fling = b("fling-blocks", true);
    private final int maxFlung = i("max-flung-per-tick", 5);
    private final BlockData bridgeData;

    private final Deque<long[]> expiry = new ArrayDeque<>();   // {blockKey, tickHetHan}
    private Location last;
    private double traveled;
    private boolean finishing;
    private int flungThisTick;

    public SpatialPathRun(GodWandPlugin plugin, Player p) {
        super(plugin, p, SkillId.SPATIAL_PATH);
        Material m = Material.matchMaterial(cfg.getString("bridge-material", "LIGHT_BLUE_STAINED_GLASS"));
        bridgeData = Bukkit.createBlockData(m == null ? Material.GLASS : m);
        last = p.getLocation();
        sound(p.getLocation(), Sound.ITEM_TRIDENT_RIPTIDE_3, 1f, 1.3f);
        plugin.packetFx().shake(p, 0.3f, 6);
    }

    @Override public boolean toggles() { return true; }

    /** Tắt bằng tay: ngừng đục, nhưng vẫn để hoàn trả dần (tránh kẹt người trong đá). */
    @Override public void stop() { finishing = true; }

    @Override
    protected boolean onTick() {
        flungThisTick = 0;
        if (!finishing && (age > duration || traveled >= maxDist)) finishing = true;
        player.setFallDistance(0);
        if (!finishing) {
            Location loc = player.getLocation();
            helix(loc);
            if (age % 12 == 0) sound(loc, Sound.BLOCK_AMETHYST_BLOCK_RESONATE, 0.6f, 1.5f);
            if (age % 16 == 1) wave(loc, 5.5, 9, 0.18f, Material.LIGHT_BLUE_CONCRETE);
            speedArcs(loc);
            double moved = loc.distance(last);
            if (moved >= step) {
                traveled += moved;
                last = loc.clone();
                carveAhead(loc);
            }
        }
        processRestores();
        return finishing && expiry.isEmpty() || age > duration + restoreDelay + 600;
    }

    @Override
    protected void onEnd(boolean cancelled) {
        if (restore) terrain.restoreAll(null); else terrain.forget();
        sound(player.getLocation(), Sound.BLOCK_BEACON_DEACTIVATE, 0.6f, 1.6f);
    }

    private void helix(Location loc) {
        Vector back = loc.getDirection().setY(0);
        if (back.lengthSquared() > 1e-4) back.normalize().multiply(-1); else back = new Vector(0, 0, 0);
        for (int s = 0; s < 2; s++) {
            double base = age * 0.45 + s * Math.PI;
            for (int j = 0; j < 7; j++) {
                double t = j / 6.0;
                double a = base + t * 2.4;
                double r = 1.4 - 0.5 * t;
                Location p = loc.clone().add(Math.cos(a) * r + back.getX() * t * 3.2, 0.2 + t * 2.4,
                        Math.sin(a) * r + back.getZ() * t * 3.2);
                world.spawnParticle(Particle.CLOUD, p, 1, 0, 0, 0, 0, null, true);
                if (j % 2 == 0) world.spawnParticle(Particle.END_ROD, p, 1, 0.02, 0.02, 0.02, 0.01, null, true);
                if (j % 2 == 1) Fx.dustT(p, Color.fromRGB(90, 220, 255), Color.WHITE, 1.3f, 1, 0.05);
            }
        }
    }

    /** Hai cung gió cong phía sau lưng, như vệt cyan trong video. */
    private void speedArcs(Location loc) {
        Vector back = loc.getDirection().setY(0);
        if (back.lengthSquared() < 1e-4) return;
        back.normalize().multiply(-1);
        Vector side = new Vector(-back.getZ(), 0, back.getX());
        for (int s = -1; s <= 1; s += 2) {
            for (int j = 0; j < 9; j++) {
                double t = j / 8.0;
                double off = Math.sin(t * Math.PI) * 1.6 * s;
                Location p = loc.clone().add(back.clone().multiply(0.6 + t * 4.2)).add(side.clone().multiply(off)).add(0, 0.9 + Math.sin(age * 0.3 + t * 3) * 0.3, 0);
                Fx.dustT(p, Color.fromRGB(120, 235, 255), Color.fromRGB(255, 255, 255), 1.0f, 1, 0.02);
            }
        }
    }

    private void carveAhead(Location loc) {
        Vector dir = loc.getDirection();
        dir.setY(Util.clamp(dir.getY(), -0.5, 0.5)).normalize();
        Vector side = new Vector(-dir.getZ(), 0, dir.getX());
        if (side.lengthSquared() < 1e-6) side = new Vector(1, 0, 0); else side.normalize();

        final Vector sideV = side;
        Set<Long> seen = new HashSet<>();
        List<Block> carve = new ArrayList<>();
        List<Block> bridge = new ArrayList<>();
        Vector base = loc.toVector();
        for (int dd = 1; dd <= reach; dd++) {
            Vector c = base.clone().add(dir.clone().multiply(dd));
            for (int w = -halfW; w <= halfW; w++) {
                Vector p = c.clone().add(side.clone().multiply(w));
                int bx = p.getBlockX(), bz = p.getBlockZ(), by = p.getBlockY();
                for (int h = 0; h < height; h++) {
                    Block bl = world.getBlockAt(bx, by + h, bz);
                    if (!bl.getType().isAir() && !bl.isLiquid() && seen.add(bl.getBlockKey())) carve.add(bl);
                }
                if (dd <= bridgeLen) {
                    Block under = world.getBlockAt(bx, by - 1, bz);
                    if ((under.getType().isAir() || under.isPassable() || under.isLiquid()) && seen.add(under.getBlockKey()))
                        bridge.add(under);
                }
            }
        }
        if (!carve.isEmpty()) {
            terrain.carve(carve, rem -> {
                if (restore) expiry.addLast(new long[]{rem.block().getBlockKey(), age + restoreDelay});
                if (fling && flungThisTick < maxFlung) {
                    flungThisTick++;
                    Location l = rem.block().getLocation().add(.5, .5, .5);
                    Vector v = l.toVector().subtract(player.getLocation().toVector()).setY(0);
                    if (v.lengthSquared() > 1e-4) v.normalize().multiply(0.35);
                    v.add(sideV.clone().multiply(Util.rnd(-0.4, 0.4))).setY(Util.rnd(0.25, 0.6));
                    swarm.debris(l, rem.data(), v, 14);
                }
            });
        }
        if (!bridge.isEmpty()) {
            terrain.place(bridge, bl -> bridgeData);
            if (restore) for (Block bl : bridge) expiry.addLast(new long[]{bl.getBlockKey(), age + restoreDelay});
            for (Block bl : bridge) if (Util.rnd() < 0.3)
                Fx.dust(bl.getLocation().add(.5, 1, .5), 120, 230, 255, 1.1f, 2, 0.2);
        }
    }

    private void processRestores() {
        if (expiry.isEmpty()) return;
        List<Long> ready = new ArrayList<>();
        int n = expiry.size();
        Location pl = player.getLocation();
        for (int k = 0; k < n; k++) {
            long[] e = expiry.peekFirst();
            if (e == null || e[1] > age) break;
            expiry.pollFirst();
            Block bl = world.getBlockAtKey(e[0]);
            // đừng hồi phục khối ngay trên người chơi
            if (bl.getLocation().add(.5, .5, .5).distanceSquared(pl.clone().add(0, 1, 0)) < 2.6 * 2.6) {
                expiry.addLast(new long[]{e[0], age + 10});
            } else ready.add(e[0]);
        }
        if (!ready.isEmpty()) terrain.restoreKeys(ready, bl -> {
            if (Util.rnd() < 0.15) world.spawnParticle(Particle.CLOUD, bl.getLocation().add(.5, .5, .5), 1, .1, .1, .1, 0.01, null, true);
        });
    }
}
