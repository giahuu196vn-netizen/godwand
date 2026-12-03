package dev.godwand.skill;

import dev.godwand.GodWandPlugin;
import dev.godwand.core.Fx;
import dev.godwand.core.RingFx;
import dev.godwand.core.Util;
import dev.godwand.wand.SkillId;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

/**
 * Golden Sword Pillars: xoáy năng lượng vàng trên trời -> chớp -> một cột kiếm khổng lồ ở giữa, các cột lớn bao quanh,
 * và hàng trăm thanh kiếm nhỏ cắm thẳng đứng chi chít trên mặt đất.
 */
public final class SwordPillarsRun extends SkillRun {
    private enum Phase { VORTEX, READY, DROP, STAY, WAIT }

    private final int vortexTicks = i("vortex-ticks", 70), dropTicks = i("drop-ticks", 70), stayTicks = i("stay-ticks", 100);
    private final double range = d("range", 90), height = d("sky-height", 70);
    private final double centerScale = d("center-scale", 60), bigScale = d("big-scale", 34), smallScale = d("small-scale", 7);
    private final int bigCount = i("big-count", 8), smallCount = i("small-count", 120);
    private final double bigRadius = d("big-radius", 16), fieldRadius = d("field-radius", 42);
    private final double damage = d("damage", 600), damageR = d("damage-radius", 60);
    private final int restoreDelay = i("restore-delay-ticks", 200);

    private final RingFx[] vortex = new RingFx[3];
    private final FlyingSwords swords;
    private Phase phase = Phase.VORTEX;
    private int phaseAge, spawned;
    private Location aim;

    public SwordPillarsRun(GodWandPlugin plugin, Player p) {
        super(plugin, p, SkillId.GOLDEN_SWORD_PILLARS);
        aim = target(range);
        swords = new FlyingSwords(scope, world, Material.GOLDEN_SWORD);
        for (int k = 0; k < 3; k++)
            vortex[k] = new RingFx(scope, pc(32), 0.25f, Bukkit.createBlockData(k == 1 ? Material.YELLOW_CONCRETE : Material.GOLD_BLOCK), aim);
        darken(aim, 150, 15000);
        sound(aim, Sound.BLOCK_END_PORTAL_SPAWN, 4f, 1.2f);
    }

    @Override public boolean acceptsInput() { return phase == Phase.READY; }
    @Override public void onUse() { if (phase == Phase.READY) startDrop(); }
    @Override protected void onEnd(boolean cancelled) { finishTerrain(bl -> { }); }

    @Override
    protected boolean onTick() {
        phaseAge++;
        if (phase == Phase.VORTEX || phase == Phase.READY) {
            if (phaseAge % 3 == 0) aim = target(range);
            drawVortex(phase == Phase.VORTEX ? Math.min(1, phaseAge / (double) vortexTicks) : 1);
        }
        switch (phase) {
            case VORTEX -> {
                if (phaseAge >= vortexTicks) {
                    phase = Phase.READY; phaseAge = 0;
                    player.sendActionBar(Component.text("Chuột phải: giáng cột kiếm", NamedTextColor.GOLD));
                }
            }
            case READY -> { if (phaseAge >= 160) startDrop(); }
            case DROP -> {
                drawVortex(Math.max(0, 1 - phaseAge / (double) dropTicks * 0.8));
                drop();
                swords.tick(this::impact, false);
                if (phaseAge >= dropTicks + 40) { phase = Phase.STAY; phaseAge = 0; }
            }
            case STAY -> {
                swords.tick(this::impact, false);
                if (phaseAge % 10 == 0) world.spawnParticle(Particle.END_ROD, aim.clone().add(0, 3, 0), pc(20), fieldRadius * .5, 6, fieldRadius * .5, 0.02, null, true);
                if (phaseAge >= stayTicks && swords.size() == 0) { swords.clear(); scope.clear(); phase = Phase.WAIT; phaseAge = 0; resetSky(); }
            }
            case WAIT -> { return phaseAge >= restoreWait(restoreDelay); }
        }
        return false;
    }

    private void resetSky() { for (Player p : playersNear(aim, 200)) p.resetPlayerTime(); }

    private void drawVortex(double p) {
        double e = Util.easeOut(p), rot = age * 0.08;
        Location c = aim.clone().add(0, height, 0);
        for (int k = 0; k < 3; k++)
            vortex[k].update(c, (12 - k * 3) * e + 0.5, rot * (k % 2 == 0 ? 1 : -1), 0.25 + k * 0.2, rot * 0.2 + k, 0.25f, 2);
        if (age % 2 == 0) for (int k = 0; k < pc(30); k++) {
            double u = k / (double) pc(30), a = rot * 2 + u * Util.TAU * 3, r = 14 * e * (1 - u * 0.85);
            world.spawnParticle(Particle.END_ROD, c.clone().add(Math.cos(a) * r, -u * 6, Math.sin(a) * r), 1, 0, 0, 0, 0, null, true);
        }
        if (age % 4 == 0) Fx.bolt(c, c.clone().add(Util.rnd(-12, 12), Util.rnd(-8, 8), Util.rnd(-12, 12)), 6, 2, Color.WHITE, Color.fromRGB(255, 220, 90));
        if (age % 12 == 0) sound(c, Sound.BLOCK_BEACON_AMBIENT, 3f, 1.4f);
    }

    private void startDrop() {
        phase = Phase.DROP; phaseAge = 0; spawned = 0;
        screenFlash(aim, 100, 0xFFFFFF, 3, 4);
        sound(aim, Sound.ENTITY_LIGHTNING_BOLT_THUNDER, 5f, 0.6f);
        // cột kiếm trung tâm
        swords.spawn(aim.clone().add(0, height + 70, 0), new Vector(0, -4.2, 0), (float) centerScale, stayTicks + 40);
    }

    private void drop() {
        if (phaseAge == 8) for (int k = 0; k < bigCount; k++) {
            double a = k * Util.TAU / bigCount;
            swords.spawn(aim.clone().add(Math.cos(a) * bigRadius, height + 50 + k * 3, Math.sin(a) * bigRadius), new Vector(0, -3.8, 0), (float) bigScale, stayTicks + 40);
        }
        if (phaseAge >= 12 && spawned < smallCount) {
            int per = Math.max(1, smallCount / Math.max(1, dropTicks - 20));
            for (int n = 0; n < per && spawned < smallCount; n++, spawned++) {
                double a = Util.rnd() * Util.TAU, r = fieldRadius * Math.sqrt(Util.rnd());
                swords.spawn(aim.clone().add(Math.cos(a) * r, 45 + Util.rnd() * 40, Math.sin(a) * r), new Vector(0, -3.2, 0), (float) smallScale, stayTicks);
            }
        }
    }

    private void impact(FlyingSwords.Sword s, Location c) {
        boolean center = s.scale >= centerScale - 0.1, big = s.scale >= bigScale - 0.1;
        if (center) {
            damageArea(c, damageR, damage, 5.0, true);
            wave(c, damageR, 30, 1.0f, Material.GOLD_BLOCK);
            wave(c, damageR * 0.6, 24, 0.7f, Material.WHITE_CONCRETE);
            sound(c, Sound.ENTITY_GENERIC_EXPLODE, 5f, 0.5f);
            shake(c, 150, 1f, 24);
            screenFlash(c, 120, 0xFFE9A0, 3, 5);
        } else if (big) {
            damageArea(c, 20, damage * 0.25, 3.0, true);
            wave(c, 18, 16, 0.4f, Material.YELLOW_CONCRETE);
            sound(c, Sound.ENTITY_GENERIC_EXPLODE, 3f, 0.7f);
            shake(c, 80, 0.6f, 10);
        } else {
            damageArea(c, 4, damage * 0.04, 1.0, true);
            if (Util.rnd() < 0.3) sound(c, Sound.ITEM_TRIDENT_HIT_GROUND, 1f, 1.2f);
        }
        double cr = center ? 9 : big ? 4.5 : 1.6;
        terrain.carve(sphereSolid(c, cr, 0.8), rem -> {
            if (Util.rnd() < (center ? 0.03 : 0.1)) swarm.debris(rem.block().getLocation().add(.5, .5, .5), rem.data(),
                    debrisVelocity(c, rem.block().getLocation(), center ? 1.8 : 0.9, center ? 1.8 : 0.9), 36);
        });
        world.spawnParticle(Particle.EXPLOSION, c, center ? 8 : 1, center ? 6 : 0, 0, center ? 6 : 0, 0, null, true);
        world.spawnParticle(Particle.END_ROD, c, pc(center ? 80 : 6), center ? 4 : .6, center ? 2 : .3, center ? 4 : .6, 0.2, null, true);
    }
}
