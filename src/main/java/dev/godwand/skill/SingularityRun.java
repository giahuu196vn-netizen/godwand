package dev.godwand.skill;

import dev.godwand.GodWandPlugin;
import dev.godwand.core.Fx;
import dev.godwand.core.RingFx;
import dev.godwand.core.Util;
import dev.godwand.wand.SkillId;
import org.bukkit.*;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;

/**
 * Singularity: lõi năng lượng tím/xanh hút sinh vật + địa hình bay xoáy vào tâm,
 * sau đó sụp đổ và địa hình được tái tạo theo batch (snapshot BlockData -> BlockQueue).
 */
public final class SingularityRun extends SkillRun {
    private enum Phase { PULL, COLLAPSE, WAIT }

    private final double range = d("range", 35), coreH = d("core-height", 10), pullR = d("pull-radius", 26);
    private final int duration = i("duration-ticks", 140), perTick = i("blocks-per-tick", 6), maxFly = i("max-flying", 230);
    private final double entityPull = d("entity-pull", 0.16), dps = d("damage-per-second", 20), collapseDmg = d("collapse-damage", 120);
    private final int restoreDelay = i("restore-delay-ticks", 20);

    private final Location core;
    private final Vortex vortex;
    private final BlockDisplay[] cubes = new BlockDisplay[3];
    private Phase phase = Phase.PULL;
    private int phaseAge;
    private float spinA;
    private final RingFx[] orbits = new RingFx[2];

    public SingularityRun(GodWandPlugin plugin, Player p) {
        super(plugin, p, SkillId.SINGULARITY);
        Location t = target(range);
        int gy = groundY(t.getBlockX(), t.getBlockZ());
        core = new Location(world, t.getX(), Math.max(t.getY(), gy) + coreH, t.getZ());
        vortex = new Vortex(world, swarm, terrain, core, pullR, maxFly);
        for (int k = 0; k < 3; k++)
            cubes[k] = Fx.bright(Fx.block(scope, core, Bukkit.createBlockData(k == 0 ? Material.BLACK_CONCRETE : k == 1 ? Material.PURPLE_CONCRETE : Material.CRYING_OBSIDIAN),
                    0.3f, 0.3f, 0.3f, new Quaternionf(), 1));
        orbits[0] = new RingFx(scope, 24, 0.12f, Bukkit.createBlockData(Material.PURPLE_CONCRETE), core);
        orbits[1] = new RingFx(scope, 24, 0.1f, Bukkit.createBlockData(Material.CYAN_CONCRETE), core);
        sound(core, Sound.BLOCK_END_PORTAL_SPAWN, 1.5f, 1.4f);
    }

    private float coreSize() {
        double g = Math.min(1, age / 20.0);
        return (float) (Util.lerp(0.3, 2.6, Util.easeOut(g)) * (phase == Phase.COLLAPSE ? Math.max(0.05, 1 - phaseAge / 14.0) : 1));
    }

    private void drawCore() {
        float s = coreSize();
        spinA += 0.25f;
        for (int k = 0; k < 3; k++) {
            if (cubes[k] == null || !cubes[k].isValid()) continue;
            float sc = s * (1 - k * 0.22f);
            Quaternionf q = new Quaternionf().rotateXYZ(spinA * (1 + k * .4f), spinA * 0.7f * (k + 1), spinA * 0.3f);
            cubes[k].teleport(core);
            Fx.animate(cubes[k], Fx.centered(new org.joml.Vector3f(sc, sc, sc), q), 1);
        }
        double g = Math.min(1, age / 20.0);
        for (int k = 0; k < 2; k++) {
            if (phase == Phase.COLLAPSE) { orbits[k].remove(); continue; }
            orbits[k].update(core, s * (2.4 + k * 1.1) * g, age * (0.12 + k * 0.05), 0.9 + k * 0.7, age * (0.03 + k * 0.02), 0.1f, 1);
        }
        // đĩa bồi tụ xoắn
        Vector nrm = new Vector(0.35, 1, 0.2).normalize();
        Vector u = nrm.clone().crossProduct(new Vector(1, 0, 0)).normalize();
        Vector v = nrm.clone().crossProduct(u).normalize();
        for (int k = 0; k < 26; k++) {
            double a = age * 0.32 + k * Util.TAU / 26;
            double r = s * (0.9 + (k % 5) * 0.55);
            Location l = core.clone().add(u.clone().multiply(Math.cos(a) * r)).add(v.clone().multiply(Math.sin(a) * r));
            if (k % 2 == 0) Fx.dust(l, 170, 110, 255, 1.3f, 1, 0.02); else Fx.dust(l, 80, 230, 255, 1.1f, 1, 0.02);
        }
        world.spawnParticle(Particle.REVERSE_PORTAL, core, 6, s * .5, s * .5, s * .5, 0.15, null, true);
        if (age % 3 == 0 && phase == Phase.PULL) {
            for (int k = 0; k < 2; k++) {
                double a = Util.rnd() * Util.TAU, r = Util.rnd(5, 11), h = Util.rnd(-6, 3);
                Fx.bolt(core, core.clone().add(Math.cos(a) * r, h, Math.sin(a) * r), 7, 1.6,
                        Color.fromRGB(190, 120, 255), Color.fromRGB(90, 230, 255));
            }
        }
    }

    @Override
    protected boolean onTick() {
        phaseAge++;
        drawCore();
        switch (phase) {
            case PULL -> {
                vortex.harvest(perTick);
                vortex.tick();
                pullEntities();
                if (age % 15 == 0) sound(core, Sound.BLOCK_PORTAL_AMBIENT, 1.6f, 0.6f);
                if (age % 20 == 0) damageTick();
                if (age >= duration) {
                    vortex.explodePieces(1.2);
                    phase = Phase.COLLAPSE; phaseAge = 0;
                    sound(core, Sound.ENTITY_GENERIC_EXPLODE, 2f, 1.5f);
                }
            }
            case COLLAPSE -> {
                if (phaseAge == 1) {
                    world.spawnParticle(Particle.EXPLOSION_EMITTER, core, 2, 1, 1, 1, 0, null, true);
                    world.spawnParticle(Particle.END_ROD, core, 120, 2.5, 2.5, 2.5, 0.4, null, true);
                    damageArea(core, 9, collapseDmg, 2.0, true);
                    wave(core.clone().subtract(0, coreH - 0.5, 0), 16, 14, 0.4f, Material.PURPLE_CONCRETE);
                    wave(core, 10, 10, 0.3f, Material.CYAN_CONCRETE);
                    shake(core, 50, 0.9f, 12);
                }
                if (phaseAge >= 14) { phase = Phase.WAIT; phaseAge = 0; }
            }
            case WAIT -> { return phaseAge >= restoreWait(restoreDelay); }
        }
        return false;
    }

    @Override
    protected void onEnd(boolean cancelled) {
        // tái tạo địa hình theo batch/tick, có hiệu ứng hạt nhẹ
        finishTerrain(bl -> {
            if (Util.rnd() < 0.12) world.spawnParticle(Particle.END_ROD, bl.getLocation().add(.5, 1, .5), 1, .2, .3, .2, 0.01, null, true);
        });
        sound(core, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1.5f, 0.8f);
    }

    private void pullEntities() {
        boolean hitPlayers = plugin.settings().affectPlayers();
        for (Entity e : world.getNearbyEntities(core, pullR, pullR, pullR)) {
            if (!(e instanceof LivingEntity le) || e.equals(player) || e instanceof org.bukkit.entity.ArmorStand) continue;
            if (e instanceof Player && !hitPlayers) continue;
            Vector to = core.toVector().subtract(le.getLocation().toVector());
            double dist = to.length();
            if (dist < 0.5) continue;
            double f = entityPull * (1.2 - dist / pullR);
            le.setVelocity(le.getVelocity().multiply(0.85).add(to.normalize().multiply(Math.max(0.03, f))));
        }
    }

    private void damageTick() {
        for (Entity e : world.getNearbyEntities(core, 9, 9, 9)) {
            if (!(e instanceof LivingEntity le) || e.equals(player) || e instanceof org.bukkit.entity.ArmorStand) continue;
            if (e instanceof Player && !plugin.settings().affectPlayers()) continue;
            le.damage(dm(dps), player);
        }
    }
}
