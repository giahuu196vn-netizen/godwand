package dev.godwand.skill;

import dev.godwand.GodWandPlugin;
import dev.godwand.core.Fx;
import dev.godwand.core.Piece;
import dev.godwand.core.Util;
import dev.godwand.wand.SkillId;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import java.util.*;

/**
 * Earth Drill: kéo khối đất/đá/cây bay lên thành mũi khoan xoắn ốc khổng lồ, xoay, lao xuống đất,
 * đục hố xoáy sâu phủ nham thạch/đá đen theo hình xoắn ốc rồi gây sát thương diện rộng.
 */
public final class EarthDrillRun extends SkillRun {
    private enum Phase { LIFT, SPIN, DIVE, AFTER, WAIT }

    private final double range = d("range", 60), gatherR = d("gather-radius", 16);
    private final int gatherCount = i("gather-count", 420);
    private final double liftH = d("lift-height", 36);
    private final int liftTicks = i("lift-ticks", 40), spinTicks = i("spin-ticks", 20), diveTicks = i("dive-ticks", 9);
    private final double drillR = d("drill-radius", 9.0), drillLen = d("drill-length", 26.0), turns = d("turns", 5.0);
    private final int shaftR = i("shaft-radius", 11), shaftDepth = i("shaft-depth", 30);
    private final double damage = d("damage", 150), damageR = d("damage-radius", 18);
    private final int restoreDelay = i("restore-delay-ticks", 600);
    private final double blockScale = d("block-scale", 1.7);
    private final List<BlockData> spiral = new ArrayList<>();

    private final Location ground;     // tâm trên mặt đất (block cao nhất + 1)
    private final List<Piece> drill = new ArrayList<>();
    private int total;
    private Phase phase = Phase.LIFT;
    private int phaseAge;
    private double tip;                // độ cao mũi khoan so với mặt đất
    private double spin;

    public EarthDrillRun(GodWandPlugin plugin, Player p) {
        super(plugin, p, SkillId.EARTH_DRILL);
        for (String s : cfg.getStringList("spiral-materials")) {
            Material m = Material.matchMaterial(s);
            if (m != null && m.isBlock()) spiral.add(Bukkit.createBlockData(m));
        }
        if (spiral.isEmpty()) { spiral.add(Bukkit.createBlockData(Material.NETHERRACK)); spiral.add(Bukkit.createBlockData(Material.BLACKSTONE)); }

        Location t = target(range);
        int gy = groundY(t.getBlockX(), t.getBlockZ());
        ground = new Location(world, t.getBlockX() + .5, gy + 1, t.getBlockZ() + .5);

        // thu thập bề mặt (đất, cỏ, cây, lá) trong bán kính
        List<Block> picks = new ArrayList<>();
        Set<Long> seen = new HashSet<>();
        for (int a = 0; a < gatherCount * 3 && picks.size() < gatherCount; a++) {
            double ang = Util.rnd() * Util.TAU, rad = gatherR * Math.sqrt(Util.rnd());
            int x = (int) Math.floor(ground.getX() + Math.cos(ang) * rad), z = (int) Math.floor(ground.getZ() + Math.sin(ang) * rad);
            if (!world.isChunkLoaded(x >> 4, z >> 4)) continue;
            Block top = topBlock(x, z);
            for (int k = 0; k < (Util.rnd() < 0.4 ? 2 : 1); k++) {
                Block bl = top.getRelative(0, -k, 0);
                if (!bl.getType().isAir() && !bl.isLiquid() && seen.add(bl.getBlockKey())) picks.add(bl);
            }
        }
        total = Math.max(1, picks.size());
        terrain.carve(picks, rem -> {
            Piece pc = swarm.spawn(rem.block().getLocation().add(.5, .5, .5), rem.data(), (float) (Util.rnd(0.8, 1.25) * blockScale));
            if (pc != null) drill.add(pc);
        });
        sound(ground, Sound.ENTITY_WARDEN_EMERGE, 1.5f, 0.6f);
        sound(ground, Sound.BLOCK_GRAVEL_BREAK, 1.5f, 0.4f);
        shake(ground, 40, 0.5f, 40);
    }

    /** Vết nứt toả ra từ tâm trên mặt đất (hạt bám địa hình). */
    private void cracks(double p) {
        if (age % 2 != 0) return;
        for (int k = 0; k < 10; k++) {
            double a = k * Util.TAU / 10 + 0.3;
            for (double dd = 1; dd < (gatherR + 4) * p; dd += 1.6) {
                int x = (int) Math.floor(ground.getX() + Math.cos(a + Math.sin(dd * 0.5) * 0.15) * dd);
                int z = (int) Math.floor(ground.getZ() + Math.sin(a + Math.sin(dd * 0.5) * 0.15) * dd);
                if (!world.isChunkLoaded(x >> 4, z >> 4)) continue;
                Fx.dustT(new Location(world, x + .5, groundY(x, z) + 1.1, z + .5), Color.fromRGB(255, 120, 40), Color.fromRGB(40, 20, 20), 1.1f, 1, 0.05);
            }
        }
    }

    private Vector slot(int idx, double spinOff, double tipY) {
        double u = (idx + 0.5) / total;
        double r = drillR * Math.pow(u, 0.85) * (idx % 3 == 0 ? 0.45 : 1.0);
        double ang = u * turns * Util.TAU + spinOff + (idx % 3) * 0.9;
        return new Vector(ground.getX() + Math.cos(ang) * r, ground.getY() + tipY + u * drillLen, ground.getZ() + Math.sin(ang) * r);
    }

    private void follow(double k, double tipY) {
        for (int i = 0; i < drill.size(); i++) {
            Piece p = drill.get(i);
            if (p.ballistic) continue;
            Vector tgt = slot(i, spin, tipY);
            p.pos.add(tgt.subtract(p.pos).multiply(k));
        }
    }

    @Override
    protected boolean onTick() {
        phaseAge++;
        switch (phase) {
            case LIFT -> {
                double t = Math.min(1, phaseAge / (double) liftTicks);
                tip = liftH * Util.easeOut(t);
                spin += 0.12 + 0.2 * t;
                follow(0.14, tip);
                world.spawnParticle(Particle.BLOCK, ground, 12, gatherR * .4, .3, gatherR * .4, 0.02, Material.DIRT.createBlockData(), true);
                if (phaseAge % 6 == 0) sound(ground, Sound.BLOCK_ROOTED_DIRT_BREAK, 1.4f, 0.5f);
                cracks(Math.min(1, phaseAge / (double) liftTicks));
                if (phaseAge >= liftTicks) { phase = Phase.SPIN; phaseAge = 0; }
            }
            case SPIN -> {
                spin += 0.45;
                follow(0.3, tip);
                Location tipLoc = ground.clone().add(0, tip + drillLen * 0.5, 0);
                world.spawnParticle(Particle.CLOUD, tipLoc, 8, drillR * .5, drillLen * .4, drillR * .5, 0.02, null, true);
                if (phaseAge % 5 == 0) sound(tipLoc, Sound.ENTITY_BREEZE_WIND_BURST, 1.2f, 0.5f);
                cracks(1);
                for (int k = 0; k < 24; k++) {
                    double u = k / 24.0, a = u * turns * Util.TAU + spin;
                    Location l = ground.clone().add(Math.cos(a) * drillR * u * 1.15, tip + u * drillLen, Math.sin(a) * drillR * u * 1.15);
                    Fx.dustT(l, Color.fromRGB(255, 150, 60), Color.fromRGB(60, 40, 40), 1.4f, 1, 0.03);
                }
                if (phaseAge >= spinTicks) {
                    phase = Phase.DIVE; phaseAge = 0;
                    sound(tipLoc, Sound.ITEM_TRIDENT_THUNDER, 2f, 0.6f);
                }
            }
            case DIVE -> {
                double t = Math.min(1, phaseAge / (double) diveTicks);
                tip = liftH * (1 - Util.easeIn(t));
                spin += 0.7;
                follow(0.65, tip);
                Location l = ground.clone().add(0, tip + 2, 0);
                world.spawnParticle(Particle.LARGE_SMOKE, l, 10, drillR * .4, .5, drillR * .4, 0.05, null, true);
                world.spawnParticle(Particle.FLAME, l, 6, drillR * .4, .5, drillR * .4, 0.05, null, true);
                if (phaseAge >= diveTicks) impact();
            }
            case AFTER -> { if (phaseAge >= 30) { phase = Phase.WAIT; phaseAge = 0; } }
            case WAIT -> { return phaseAge >= restoreWait(restoreDelay); }
        }
        return false;
    }

    @Override
    protected void onEnd(boolean cancelled) {
        finishTerrain(bl -> { if (Util.rnd() < 0.1) world.spawnParticle(Particle.HAPPY_VILLAGER, bl.getLocation().add(.5, 1, .5), 1, .2, .2, .2, 0, null, true); });
    }

    private void impact() {
        // mảnh khoan văng tung toé
        for (Piece p : drill) {
            Vector v = p.pos.clone().subtract(ground.toVector());
            v.setY(0);
            if (v.lengthSquared() < 1e-4) v = new Vector(Util.rnd() - .5, 0, Util.rnd() - .5);
            v.normalize().multiply(Util.rnd(0.5, 1.6)).setY(Util.rnd(0.3, 1.0));
            p.launch(v, 28 + (int) (Util.rnd() * 14));
        }

        int cx = ground.getBlockX(), cz = ground.getBlockZ(), gy = ground.getBlockY() - 1;
        List<Block> carve = new ArrayList<>();
        List<Block> coat = new ArrayList<>();
        Map<Long, Integer> pattern = new HashMap<>();
        int arms = 3;
        int ext = shaftR + 5;
        for (int dy = 0; dy < shaftDepth; dy++) {
            double r = shaftR * (1 - 0.7 * dy / (double) shaftDepth) + 0.5;
            int by = gy - dy;
            if (by < world.getMinHeight() + 2) break;
            for (int dx = -ext; dx <= ext; dx++) for (int dz = -ext; dz <= ext; dz++) {
                double dist = Math.sqrt(dx * dx + dz * dz);
                Block bl = world.getBlockAt(cx + dx, by, cz + dz);
                if (bl.getType().isAir() || bl.isLiquid()) continue;
                boolean wall = dist > r && dist <= r + 1.6;
                boolean surface = dy == 0 && dist > r && dist <= shaftR + 5;
                if (dist <= r) carve.add(bl);
                else if (wall || surface) {
                    coat.add(bl);
                    double ang = Math.atan2(dz, dx);
                    int idx = (int) Math.floor(((ang / Util.TAU) * arms + dist * 0.18 + dy * 0.12 + 10) * spiral.size());
                    pattern.put(bl.getBlockKey(), Math.floorMod(idx, spiral.size()));
                }
            }
        }
        terrain.carve(carve, null);
        terrain.place(coat, bl -> spiral.get(pattern.getOrDefault(bl.getBlockKey(), 0)));

        for (int k = 0; k < 10; k++) {
            double a = k * Util.TAU / 10, rr = Util.rnd(shaftR, damageR);
            Location g = ground.clone().add(Math.cos(a) * rr, 0.3, Math.sin(a) * rr);
            Fx.bolt(ground.clone().add(0, 14, 0), g, 8, 2.0, Color.fromRGB(255, 160, 60), Color.WHITE);
        }
        damageArea(ground, damageR, damage, 2.8, true);
        world.spawnParticle(Particle.EXPLOSION_EMITTER, ground, 4, 2, .5, 2, 0, null, true);
        world.spawnParticle(Particle.LAVA, ground, 40, shaftR * .5, .5, shaftR * .5, 0, null, true);
        world.spawnParticle(Particle.CLOUD, ground, 80, shaftR * .6, .5, shaftR * .6, 0.25, null, true);
        sound(ground, Sound.ENTITY_GENERIC_EXPLODE, 2.5f, 0.5f);
        sound(ground, Sound.BLOCK_ANVIL_LAND, 2f, 0.4f);
        wave(ground, damageR * 1.7, 16, 0.6f, Material.ORANGE_CONCRETE);
        wave(ground, damageR * 1.1, 12, 0.4f, Material.BLACK_CONCRETE);
        shake(ground, 60, 1f, 20);
        phase = Phase.AFTER;
        phaseAge = 0;
    }
}
