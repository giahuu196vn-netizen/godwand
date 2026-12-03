package dev.godwand.skill;

import dev.godwand.GodWandPlugin;
import dev.godwand.core.Fx;
import dev.godwand.core.RingFx;
import dev.godwand.core.Util;
import dev.godwand.wand.SkillId;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.*;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Vector;

/**
 * Sword Rain: hạt tím/vàng quanh người -> vòm kiếm vàng xếp vòng trên trời -> chuột phải: mưa kiếm dồn dập,
 * cuối chiêu giáng các cột kiếm vàng khổng lồ ở giữa khu vực. Shift/chuột trái để dừng.
 */
public final class SwordRainRun extends SkillRun {
    private enum Phase { SUMMON, READY, FIRE, WAIT }

    private final int summonTicks = i("summon-ticks", 50), readyMax = i("ready-max-ticks", 400), fireTicks = i("fire-ticks", 220);
    private final int swordCount = i("sword-count", 16), perTick = i("swords-per-tick", 2), maxAlive = i("max-alive", 70);
    private final double haloR = d("halo-radius", 9), haloH = d("halo-height", 20), scale = d("sword-scale", 8);
    private final double range = d("range", 70), spread = d("spread", 16), speed = d("speed", 2.4);
    private final double damage = d("damage", 90), impactR = d("impact-radius", 6), craterR = d("crater-radius", 3.2);
    private final double pillarDamage = d("pillar-damage", 500), pillarScale = d("pillar-scale", 40);
    private final int restoreDelay = i("restore-delay-ticks", 200);

    private final ItemStack gold = new ItemStack(Material.GOLDEN_SWORD);
    private final ItemDisplay[] halo;
    private final RingFx ring1, ring2;
    private final FlyingSwords swords;
    private Phase phase = Phase.SUMMON;
    private int phaseAge;
    private Location aim;
    private boolean pillarsDone;

    public SwordRainRun(GodWandPlugin plugin, Player p) {
        super(plugin, p, SkillId.SWORD_RAIN);
        Location at = p.getLocation();
        swords = new FlyingSwords(scope, world, Material.GOLDEN_SWORD);
        halo = new ItemDisplay[pc(swordCount)];
        for (int k = 0; k < halo.length; k++) halo[k] = Fx.item(scope, at, gold, 0.1f, 2);
        ring1 = new RingFx(scope, pc(32), 0.22f, Bukkit.createBlockData(Material.GOLD_BLOCK), at);
        ring2 = new RingFx(scope, pc(24), 0.16f, Bukkit.createBlockData(Material.YELLOW_CONCRETE), at);
        aim = target(range);
        sound(at, Sound.BLOCK_BEACON_ACTIVATE, 3f, 1.4f);
    }

    @Override public boolean acceptsInput() { return phase == Phase.READY || (phase == Phase.SUMMON && phaseAge > summonTicks * 0.6); }

    @Override
    public void onUse() {
        if (phase == Phase.FIRE || phase == Phase.WAIT) return;
        phase = Phase.FIRE; phaseAge = 0;
        sound(player.getLocation(), Sound.ENTITY_ENDER_DRAGON_GROWL, 3f, 1.3f);
        shake(player.getLocation(), 60, 0.4f, 12);
    }

    @Override protected void onEnd(boolean cancelled) { finishTerrain(bl -> { }); }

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
                if (phaseAge == (int) (fireTicks * 0.7) && !pillarsDone) pillars();
                swords.tick(this::impact, true);
                if (phaseAge % 20 == 0) player.sendActionBar(Component.text("Mưa kiếm: " + Math.max(0, (fireTicks - phaseAge) / 20) + "s", NamedTextColor.GOLD));
                if (phaseAge > fireTicks && swords.size() == 0) { swords.clear(); scope.clear(); phase = Phase.WAIT; phaseAge = 0; }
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
        for (int k = 0; k < halo.length; k++) {
            double a = rot + k * Util.TAU / halo.length;
            Location l = base.clone().add(Math.cos(a) * haloR * e, Math.sin(age * 0.1 + k) * 0.4, Math.sin(a) * haloR * e);
            Fx.aimItem(halo[k], l, new Vector(Math.cos(a) * 0.3, -1, Math.sin(a) * 0.3), (float) (scale * e * 0.85 + 0.1), 2);
        }
        Location rc = base.clone().add(0, 2, 0);
        ring1.update(rc, haloR * 1.2 * e, rot, 0, 0, 0.22f, 2);
        ring2.update(rc, haloR * 0.8 * e, -rot * 1.5, 0, 0, 0.16f, 2);
        if (age % 2 == 0) for (int k = 0; k < pc(24); k++) {
            double a = rot + k * Util.TAU / pc(24);
            Fx.dustT(rc.clone().add(Math.cos(a) * haloR * 1.2 * e, 0, Math.sin(a) * haloR * 1.2 * e),
                    Color.fromRGB(255, 240, 150), Color.fromRGB(190, 110, 255), 1.4f, 1, 0.03);
        }
        if (age % 6 == 0) world.spawnParticle(Particle.END_ROD, base, pc(6), haloR * .6, 1, haloR * .6, 0.02, null, true);
        if (phase == Phase.SUMMON && age % 3 == 0)
            Fx.dustT(player.getLocation().add(Util.rnd(-2, 2), Util.rnd(0, 3), Util.rnd(-2, 2)), Color.fromRGB(200, 120, 255), Color.fromRGB(255, 220, 90), 1.4f, 3, 0.2);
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
            if (!swords.spawn(from, v.normalize().multiply(speed), (float) (scale * 0.9), 30)) break;
        }
        if (phaseAge % 3 == 0) sound(base, Sound.ITEM_TRIDENT_RIPTIDE_3, 1.5f, (float) Util.rnd(1.2, 1.8));
    }

    /** Cột kiếm vàng khổng lồ giáng xuống giữa vùng nhắm. */
    private void pillars() {
        pillarsDone = true;
        int n = 4;
        for (int k = 0; k < n; k++) {
            double a = k * Util.TAU / n + 0.4, r = k == 0 ? 0 : spread * 0.4;
            Location from = aim.clone().add(Math.cos(a) * r, 90 + k * 8, Math.sin(a) * r);
            swords.spawn(from, new Vector(0, -3.4, 0), (float) (k == 0 ? pillarScale : pillarScale * 0.6), 120);
        }
        sound(aim, Sound.ITEM_TRIDENT_THUNDER, 4f, 0.6f);
    }

    private void impact(FlyingSwords.Sword s, Location c) {
        boolean big = s.scale > scale * 2;
        damageArea(c, big ? impactR * 4 : impactR, big ? pillarDamage : damage, big ? 3.5 : 1.6, true);
        double cr = big ? craterR * 2.5 : craterR;
        terrain.carve(sphereSolid(c, cr, 0.8), rem -> {
            if (Util.rnd() < (big ? 0.06 : 0.12)) swarm.debris(rem.block().getLocation().add(.5, .5, .5), rem.data(),
                    debrisVelocity(c, rem.block().getLocation(), 0.9, 0.9), 30);
        });
        world.spawnParticle(Particle.EXPLOSION, c, big ? 6 : 1, big ? 4 : 0, 0, big ? 4 : 0, 0, null, true);
        world.spawnParticle(Particle.END_ROD, c, pc(14), 1.2, 0.6, 1.2, 0.15, null, true);
        if (big || Util.rnd() < 0.15) wave(c, impactR * (big ? 4 : 1.3), big ? 20 : 10, big ? 0.6f : 0.18f, Material.GOLD_BLOCK);
        if (big || Util.rnd() < 0.5) sound(c, Sound.ENTITY_GENERIC_EXPLODE, big ? 4f : 1.2f, big ? 0.6f : 1.5f);
        shake(c, big ? 80 : 30, big ? 0.9f : 0.25f, big ? 16 : 4);
    }
}
