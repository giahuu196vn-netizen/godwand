package dev.godwand.skill;

import dev.godwand.GodWandPlugin;
import dev.godwand.core.Fx;
import dev.godwand.core.RingFx;
import dev.godwand.core.Util;
import dev.godwand.wand.SkillId;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;

import java.util.ArrayList;
import java.util.List;

/**
 * Fuga: tụ lửa cam đỏ quanh người (vòng lửa, hạt xoáy, ánh nóng tăng dần), chuột phải giáng thiên thạch lửa xuống
 * vùng đang nhắm; nổ diện rộng, đào hố và phủ bề mặt bằng đá/nham thạch/tàn tích (có lửa).
 */
public final class FugaRun extends SkillRun {
    private enum Phase { CHARGE, FALL, AFTER, WAIT }

    private final int chargeTicks = i("charge-ticks", 100), afterTicks = i("burn-ticks", 120), restoreDelay = i("restore-delay-ticks", 300);
    private final double range = d("range", 90), skyH = d("meteor-height", 100), meteorSize = d("meteor-size", 10);
    private final double craterR = d("crater-radius", 16), ruinR = d("ruin-radius", 34), damage = d("damage", 450), damageR = d("damage-radius", 45);
    private final boolean placeFire = b("place-fire", true), ruin = b("place-ruins", true);

    private final List<BlockData> ruinBlocks = new ArrayList<>();
    private final RingFx fireRing, fireRing2, aimRing;
    private EnergyOrb meteor;
    private Phase phase = Phase.CHARGE;
    private int phaseAge;
    private Location aim, mpos;
    private Vector mdir;
    private double mspeed = 2.0;

    public FugaRun(GodWandPlugin plugin, Player p) {
        super(plugin, p, SkillId.FUGA);
        List<String> names = cfg.getStringList("ruin-blocks");
        if (names.isEmpty()) names = List.of("MAGMA_BLOCK", "COBBLESTONE", "ANDESITE", "GRANITE", "DEEPSLATE", "BLACKSTONE", "COBBLED_DEEPSLATE", "MAGMA_BLOCK");
        for (String n : names) {
            Material m = Material.matchMaterial(n);
            if (m != null && m.isBlock()) ruinBlocks.add(Bukkit.createBlockData(m));
        }
        if (ruinBlocks.isEmpty()) ruinBlocks.add(Bukkit.createBlockData(Material.COBBLESTONE));
        Location at = p.getLocation();
        fireRing = new RingFx(scope, pc(32), 0.25f, Bukkit.createBlockData(Material.ORANGE_CONCRETE), at);
        fireRing2 = new RingFx(scope, pc(24), 0.18f, Bukkit.createBlockData(Material.RED_CONCRETE), at);
        aimRing = new RingFx(scope, pc(32), 0.18f, Bukkit.createBlockData(Material.ORANGE_CONCRETE), at);
        aim = target(range);
        sound(at, Sound.ITEM_FIRECHARGE_USE, 3f, 0.5f);
    }

    @Override public boolean acceptsInput() { return phase == Phase.CHARGE && phaseAge > 30; }

    @Override
    public void onUse() {
        if (phase != Phase.CHARGE) return;
        phase = Phase.FALL; phaseAge = 0;
        aim = target(range);
        Vector off = new Vector(-28, skyH, -16);
        mpos = aim.clone().add(off);
        mdir = aim.toVector().subtract(mpos.toVector()).normalize();
        meteor = new EnergyOrb(scope, Material.MAGMA_BLOCK, Material.ORANGE_STAINED_GLASS, mpos);
        sound(mpos, Sound.ENTITY_BLAZE_SHOOT, 4f, 0.5f);
        sound(player.getLocation(), Sound.ENTITY_ENDER_DRAGON_GROWL, 3f, 0.6f);
        screenFlash(player.getLocation(), 60, 0xFF7A20, 2, 6);
    }

    @Override protected void onEnd(boolean cancelled) { finishTerrain(bl -> world.spawnParticle(Particle.FLAME, bl.getLocation().add(.5, 1, .5), 1, .2, .2, .2, 0.01, null, true)); }

    @Override
    protected boolean onTick() {
        phaseAge++;
        switch (phase) {
            case CHARGE -> {
                double p = Math.min(1, phaseAge / (double) chargeTicks), e = Util.easeOut(p);
                Location pl = player.getLocation();
                fireRing.update(pl.clone().add(0, 0.2 + p, 0), 3 + 3 * e, age * 0.2, 0, 0, 0.25f, 2);
                fireRing2.update(pl.clone().add(0, 1.4, 0), 2 + 2 * e, -age * 0.3, 0.3, age * 0.05, 0.18f, 2);
                for (int k = 0; k < pc(10); k++) {
                    double a = age * 0.35 + k * Util.TAU / 10, r = (2 + 3 * e) * (0.6 + 0.4 * Math.sin(k + age * 0.2));
                    Fx.dustT(pl.clone().add(Math.cos(a) * r, (age * 0.15 + k * 0.4) % 4, Math.sin(a) * r), Color.fromRGB(255, 220, 80), Color.fromRGB(220, 40, 10), 1.6f, 1, 0.03);
                }
                world.spawnParticle(Particle.FLAME, pl.clone().add(0, 1, 0), pc(4), 1.5 + e, 1, 1.5 + e, 0.04, null, true);
                if (age % 20 == 0) sound(pl, Sound.BLOCK_FIRE_AMBIENT, 2f, 0.5f);
                if (age % 5 == 0) shake(pl, 30, (float) (0.1 + 0.3 * p), 4);
                if (phaseAge % 3 == 0) aim = target(range);
                aimRing.update(aim.clone().add(0, 0.2, 0), 6 + 10 * e, -age * 0.08, 0, 0, 0.18f, 2);
                if (phaseAge % 20 == 0) player.sendActionBar(Component.text("Chuột phải: giáng thiên thạch", NamedTextColor.GOLD));
                if (phaseAge >= chargeTicks + 80) onUse();
            }
            case FALL -> { if (fall()) { phase = Phase.AFTER; phaseAge = 0; } }
            case AFTER -> {
                aftermath();
                if (phaseAge >= afterTicks) { scope.clear(); phase = Phase.WAIT; phaseAge = 0; }
            }
            case WAIT -> { return phaseAge >= restoreWait(restoreDelay); }
        }
        return false;
    }

    private boolean fall() {
        mspeed = Math.min(4.2, mspeed + 0.08);
        mpos.add(mdir.clone().multiply(mspeed));
        meteor.update(mpos, (float) meteorSize, age);
        world.spawnParticle(Particle.FLAME, mpos, pc(12), meteorSize * .4, meteorSize * .4, meteorSize * .4, 0.1, null, true);
        world.spawnParticle(Particle.LARGE_SMOKE, mpos.clone().subtract(mdir.clone().multiply(meteorSize * .6)), pc(8), meteorSize * .4, meteorSize * .4, meteorSize * .4, 0.05, null, true);
        Fx.dustT(mpos, Color.fromRGB(255, 200, 60), Color.fromRGB(200, 30, 0), 3f, pc(10), meteorSize * 0.4);
        if (phaseAge % 3 == 0) { sound(mpos, Sound.ENTITY_BLAZE_SHOOT, 3f, 0.5f); shake(aim, 120, 0.3f, 4); }
        boolean hit = mpos.getY() <= aim.getY() + 1 || (!mpos.getBlock().isPassable() && mpos.distanceSquared(aim) < 900);
        if (!hit) return false;
        impact();
        return true;
    }

    private void impact() {
        meteor.remove();
        Location c = aim.clone();
        int cy = c.getBlockY();
        screenFlash(c, 150, 0xFFB060, 3, 8);
        sound(c, Sound.ENTITY_GENERIC_EXPLODE, 6f, 0.4f);
        sound(c, Sound.ENTITY_WARDEN_SONIC_BOOM, 6f, 0.6f);
        shake(c, 150, 1f, 30);
        wave(c, damageR, 36, 1.0f, Material.ORANGE_CONCRETE);
        wave(c, damageR * 0.6, 28, 0.7f, Material.YELLOW_CONCRETE);
        world.spawnParticle(Particle.EXPLOSION_EMITTER, c, 5, 6, 3, 6, 0, null, true);
        world.spawnParticle(Particle.LAVA, c, pc(80), 10, 4, 10, 0, null, true);
        world.spawnParticle(Particle.FLAME, c, pc(150), 14, 6, 14, 0.4, null, true);
        damageArea(c, damageR, damage, 4.5, true);
        if (!chunksLoaded(c, ruinR + 2)) return;
        // đào hố
        terrain.carve(sphereSolid(c, craterR, 0.5), rem -> {
            if (Util.rnd() < 0.03) swarm.debris(rem.block().getLocation().add(.5, .5, .5), rem.data(),
                    debrisVelocity(c, rem.block().getLocation(), 1.8, 1.8), 50);
        });
        if (!ruin) return;
        // phủ tàn tích: tính theo hình dạng hố (không phụ thuộc thứ tự thực thi)
        List<Block> layer = new ArrayList<>(), above = new ArrayList<>();
        int R = (int) Math.ceil(ruinR);
        for (int dx = -R; dx <= R; dx++) for (int dz = -R; dz <= R; dz++) {
            double dist = Math.sqrt(dx * dx + dz * dz);
            if (dist > ruinR || (dist > craterR * 0.8 && Util.rnd() < dist / ruinR * 0.6)) continue;
            int x = c.getBlockX() + dx, z = c.getBlockZ() + dz;
            int y = dist < craterR ? (int) Math.floor(cy - 0.5 * Math.sqrt(craterR * craterR - dist * dist)) : groundY(x, z);
            Block b = world.getBlockAt(x, y, z);
            layer.add(b);
            if (Util.rnd() < 0.5) layer.add(b.getRelative(0, -1, 0));
            if (placeFire && Util.rnd() < 0.18) above.add(b.getRelative(0, 1, 0));
        }
        terrain.place(layer, b -> b.getType().isAir() ? null : ruinBlocks.get((int) (Util.rnd() * ruinBlocks.size())));
        if (placeFire) terrain.place(above, b -> b.getType().isAir() ? Bukkit.createBlockData(Material.FIRE) : null);
    }

    private void aftermath() {
        Location c = aim;
        if (phaseAge % 2 == 0) {
            world.spawnParticle(Particle.LARGE_SMOKE, c.clone().add(0, 3, 0), pc(25), ruinR * .4, 6, ruinR * .4, 0.05, null, true);
            world.spawnParticle(Particle.FLAME, c.clone().add(0, 1, 0), pc(15), ruinR * .4, 2, ruinR * .4, 0.04, null, true);
            world.spawnParticle(Particle.LAVA, c.clone().add(0, 2, 0), pc(6), ruinR * .4, 3, ruinR * .4, 0, null, true);
        }
        if (phaseAge % 20 == 0) {
            for (Entity e : world.getNearbyEntities(c, craterR * 1.6, 20, craterR * 1.6))
                if (e instanceof LivingEntity le && !e.equals(player) && !(e instanceof org.bukkit.entity.ArmorStand)
                        && (!(e instanceof Player) || hitPlayers())) le.setFireTicks(100);
            sound(c, Sound.BLOCK_LAVA_AMBIENT, 3f, 0.6f);
        }
    }
}
