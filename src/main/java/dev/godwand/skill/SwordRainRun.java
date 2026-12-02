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
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Sword Rain (video 5512/5517): vòng kiếm vàng khổng lồ lơ lửng trên đầu, chuột phải để thả mưa kiếm
 * lao xuống điểm đang nhìn. Ngồi xuống (Shift) hoặc chuột trái để dừng.
 */
public final class SwordRainRun extends SkillRun {
    private enum Phase { SUMMON, READY, FIRE, WAIT }

    private static final class Sword {
        ItemDisplay d;
        Vector pos, vel;
        int age, stuckAge;
        boolean stuck;
    }

    private final int summonTicks = i("summon-ticks", 50), readyMax = i("ready-max-ticks", 400), fireTicks = i("fire-ticks", 220);
    private final int swordCount = i("sword-count", 14), perTick = i("swords-per-tick", 2), maxAlive = i("max-alive", 70);
    private final double haloR = d("halo-radius", 9), haloH = d("halo-height", 20), scale = d("sword-scale", 9);
    private final double range = d("range", 70), spread = d("spread", 16), speed = d("speed", 2.4);
    private final double damage = d("damage", 90), impactR = d("impact-radius", 6), craterR = d("crater-radius", 3.2);
    private final int restoreDelay = i("restore-delay-ticks", 200);

    private final ItemStack gold = new ItemStack(Material.GOLDEN_SWORD);
    private final ItemDisplay[] halo;
    private final RingFx ring1, ring2;
    private final List<Sword> swords = new ArrayList<>();
    private Phase phase = Phase.SUMMON;
    private int phaseAge;
    private Location aim;

    public SwordRainRun(GodWandPlugin plugin, Player p) {
        super(plugin, p, SkillId.SWORD_RAIN);
        Location at = p.getLocation();
        halo = new ItemDisplay[swordCount];
        for (int k = 0; k < swordCount; k++) halo[k] = Fx.item(scope, at, gold, 0.1f, 2);
        ring1 = new RingFx(scope, 32, 0.22f, Bukkit.createBlockData(Material.GOLD_BLOCK), at);
        ring2 = new RingFx(scope, 24, 0.16f, Bukkit.createBlockData(Material.YELLOW_CONCRETE), at);
        aim = target(range);
        sound(at, Sound.BLOCK_BEACON_ACTIVATE, 3f, 1.4f);
        sound(at, Sound.ITEM_TRIDENT_THUNDER, 2f, 1.2f);
    }

    @Override public boolean acceptsInput() { return phase == Phase.READY || (phase == Phase.SUMMON && phaseAge > summonTicks * 0.6); }

    @Override
    public void onUse() {
        if (phase == Phase.FIRE || phase == Phase.WAIT) return;
        phase = Phase.FIRE; phaseAge = 0;
        sound(player.getLocation(), Sound.ENTITY_ENDER_DRAGON_GROWL, 3f, 1.3f);
        shake(player.getLocation(), 60, 0.4f, 12);
    }

    @Override
    protected void onEnd(boolean cancelled) {
        finishTerrain(bl -> { });
    }

    @Override
    protected boolean onTick() {
        phaseAge++;
        if (age > 8 && player.isSneaking()) return true;
        switch (phase) {
            case SUMMON -> {
                drawHalo(Math.min(1, phaseAge / (double) summonTicks));
                if (phaseAge >= summonTicks) {
                    phase = Phase.READY; phaseAge = 0;
                    player.sendActionBar(Component.text("Chuột phải: thả mưa kiếm | Shift: dừng", NamedTextColor.GOLD));
                }
            }
            case READY -> { drawHalo(1); if (phaseAge >= readyMax) return true; }
            case FIRE -> {
                drawHalo(1);
                if (phaseAge <= fireTicks) fire();
                updateSwords();
                if (phaseAge % 20 == 0) player.sendActionBar(Component.text("Mưa kiếm: " + Math.max(0, (fireTicks - phaseAge) / 20) + "s", NamedTextColor.GOLD));
                if (phaseAge > fireTicks && swords.isEmpty()) { scope.clear(); phase = Phase.WAIT; phaseAge = 0; }
            }
            case WAIT -> { return phaseAge >= restoreWait(restoreDelay); }
        }
        return false;
    }

    private Location haloBase() { return player.getLocation().add(0, haloH, 0); }

    private void drawHalo(double p) {
        double e = Util.easeOut(p);
        Location base = haloBase();
        double rot = age * 0.03;
        for (int k = 0; k < swordCount; k++) {
            double a = rot + k * Util.TAU / swordCount;
            Location l = base.clone().add(Math.cos(a) * haloR * e, Math.sin(age * 0.1 + k) * 0.4, Math.sin(a) * haloR * e);
            Fx.aimItem(halo[k], l, new Vector(Math.cos(a) * 0.3, -1, Math.sin(a) * 0.3), (float) (scale * e * 0.85 + 0.1), 2);
        }
        Location rc = base.clone().add(0, 2, 0);
        ring1.update(rc, haloR * 1.2 * e, rot, 0, 0, 0.22f, 2);
        ring2.update(rc, haloR * 0.8 * e, -rot * 1.5, 0, 0, 0.16f, 2);
        if (age % 2 == 0) for (int k = 0; k < 24; k++) {
            double a = rot + k * Util.TAU / 24;
            Fx.dustT(rc.clone().add(Math.cos(a) * haloR * 1.2 * e, 0, Math.sin(a) * haloR * 1.2 * e),
                    Color.fromRGB(255, 240, 150), Color.fromRGB(255, 170, 40), 1.4f, 1, 0.03);
        }
        if (age % 6 == 0) world.spawnParticle(Particle.END_ROD, base, 6, haloR * .6, 1, haloR * .6, 0.02, null, true);
    }

    private void fire() {
        if (phaseAge % 3 == 0) aim = target(range);
        Location base = haloBase();
        for (int n = 0; n < perTick && swords.size() < maxAlive; n++) {
            double a = Util.rnd() * Util.TAU, r = haloR * Util.rnd(0.2, 1.0);
            Location from = base.clone().add(Math.cos(a) * r, 0, Math.sin(a) * r);
            double ra = Util.rnd() * Util.TAU, rr = spread * Math.sqrt(Util.rnd());
            Location to = aim.clone().add(Math.cos(ra) * rr, 0, Math.sin(ra) * rr);
            Vector v = to.toVector().subtract(from.toVector());
            if (v.lengthSquared() < 1) continue;
            Sword s = new Sword();
            s.pos = from.toVector();
            s.vel = v.normalize().multiply(speed);
            s.d = Fx.item(scope, from, gold, (float) (scale * 0.9), 1);
            if (s.d == null) break;
            swords.add(s);
        }
        if (phaseAge % 3 == 0) sound(base, Sound.ITEM_TRIDENT_RIPTIDE_3, 1.5f, (float) Util.rnd(1.2, 1.8));
    }

    private void updateSwords() {
        for (Iterator<Sword> it = swords.iterator(); it.hasNext(); ) {
            Sword s = it.next();
            s.age++;
            if (s.stuck) {
                s.stuckAge++;
                if (s.stuckAge > 30) { scope.remove(s.d); it.remove(); }
                continue;
            }
            s.pos.add(s.vel);
            Location l = s.pos.toLocation(world);
            Fx.aimItem(s.d, l, s.vel, (float) (scale * 0.9), 1);
            Fx.dustT(l, Color.fromRGB(255, 245, 170), Color.fromRGB(255, 180, 40), 1.6f, 2, 0.15);
            Block b = l.getBlock();
            if ((!b.isPassable() && !b.isLiquid()) || s.age > 140 || l.getY() < world.getMinHeight() + 1) impact(s);
        }
    }

    private void impact(Sword s) {
        s.stuck = true;
        s.pos.subtract(s.vel.clone().multiply(0.4));
        Location c = s.pos.toLocation(world);
        if (!world.isChunkLoaded(c.getBlockX() >> 4, c.getBlockZ() >> 4)) return;
        damageArea(c, impactR, damage, 1.6, true);
        terrain.carve(sphereSolid(c, craterR, 0.8), rem -> {
            if (Util.rnd() < 0.12) swarm.debris(rem.block().getLocation().add(.5, .5, .5), rem.data(),
                    debrisVelocity(c, rem.block().getLocation(), 0.9, 0.9), 30);
        });
        world.spawnParticle(Particle.EXPLOSION, c, 1, 0, 0, 0, 0, null, true);
        world.spawnParticle(Particle.END_ROD, c, 14, 1.2, 0.6, 1.2, 0.15, null, true);
        Fx.dustT(c, Color.fromRGB(255, 240, 150), Color.fromRGB(255, 160, 30), 2.2f, 10, 1.0);
        if (Util.rnd() < 0.15) wave(c, impactR * 1.3, 10, 0.18f, Material.GOLD_BLOCK);
        if (Util.rnd() < 0.5) sound(c, Sound.ENTITY_GENERIC_EXPLODE, 1.2f, 1.5f);
        shake(c, 30, 0.25f, 4);
    }
}
