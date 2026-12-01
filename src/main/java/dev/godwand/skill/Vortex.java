package dev.godwand.skill;

import dev.godwand.core.Piece;
import dev.godwand.core.Swarm;
import dev.godwand.core.TerrainEditor;
import dev.godwand.core.Util;
import org.bukkit.HeightMap;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Hút địa hình thành các khối xoáy vào lõi (dùng chung cho Singularity và Supernova). */
final class Vortex {
    private final World world;
    private final Swarm swarm;
    private final TerrainEditor terrain;
    final Location core;
    private final double pullRadius;
    private final int maxFlying;
    double inward = 0.35, spin = 0.22, consumeR = 1.0;
    int consumed;

    Vortex(World world, Swarm swarm, TerrainEditor terrain, Location core, double pullRadius, int maxFlying) {
        this.world = world; this.swarm = swarm; this.terrain = terrain;
        this.core = core; this.pullRadius = pullRadius; this.maxFlying = maxFlying;
    }

    /** Lấy tối đa {@code count} block bề mặt ngẫu nhiên trong bán kính hút. */
    void harvest(int count) {
        List<Block> picks = new ArrayList<>(count);
        Set<Long> seen = new HashSet<>();
        for (int attempt = 0; attempt < count * 3 && picks.size() < count; attempt++) {
            double ang = Util.rnd() * Util.TAU;
            double rad = pullRadius * Math.sqrt(Util.rnd());
            int x = (int) Math.floor(core.getX() + Math.cos(ang) * rad);
            int z = (int) Math.floor(core.getZ() + Math.sin(ang) * rad);
            if (!world.isChunkLoaded(x >> 4, z >> 4)) continue;
            Block b = world.getBlockAt(x, world.getHighestBlockYAt(x, z, HeightMap.MOTION_BLOCKING), z);
            if (b.getType().isAir() || b.isLiquid() || !seen.add(b.getBlockKey())) continue;
            picks.add(b);
        }
        terrain.carve(picks, rem -> {
            if (swarm.size() >= maxFlying) return;
            Location l = rem.block().getLocation().add(.5, .5, .5);
            Piece p = swarm.spawn(l, rem.data(), (float) Util.rnd(0.7, 1.1));
            if (p == null) return;
            p.orbit = true;
            double dx = l.getX() - core.getX(), dz = l.getZ() - core.getZ();
            p.r = Math.hypot(dx, dz);
            p.a = Math.atan2(dz, dx);
            p.h = l.getY() - core.getY();
        });
    }

    /** Cập nhật quỹ đạo xoắn ốc; xoá khối đã vào tâm. */
    void tick() {
        for (Piece p : new ArrayList<>(swarm.all())) {
            if (!p.orbit) continue;
            p.a += spin + 1.6 / (p.r + 3) * 0.25;
            p.r -= inward + p.r * 0.045;
            p.h *= 0.945;
            Vector pos = p.pos;
            pos.setX(core.getX() + Math.cos(p.a) * Math.max(0, p.r));
            pos.setZ(core.getZ() + Math.sin(p.a) * Math.max(0, p.r));
            pos.setY(core.getY() + p.h);
            if (p.r < consumeR) {
                world.spawnParticle(org.bukkit.Particle.REVERSE_PORTAL, pos.toLocation(world), 3, .1, .1, .1, .05, null, true);
                swarm.kill(p);
                consumed++;
            }
        }
    }

    /** Biến mọi khối còn bay thành mảnh vỡ văng ra ngoài. */
    void explodePieces(double speed) {
        for (Piece p : new ArrayList<>(swarm.all())) {
            if (!p.orbit) continue;
            Vector v = p.pos.clone().subtract(core.toVector());
            if (v.lengthSquared() < 1e-4) v = new Vector(Util.rnd() - .5, .2, Util.rnd() - .5);
            v.normalize().multiply(speed * Util.rnd(0.4, 1.2)).setY(Util.rnd(0.2, 0.9));
            p.launch(v, 30 + (int) (Util.rnd() * 20));
        }
    }
}
