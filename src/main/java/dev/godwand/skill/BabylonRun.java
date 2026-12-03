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
 * Babylon Sword Barrage: bức tường/vòm nhiều vòng tròn đồng tâm vàng kim phía sau/trên người chơi,
 * chuột phải để kiếm ánh sáng lao ra từ các vòng về vùng đang nhắm, Shift để dừng.
 */
public final class BabylonRun extends SkillRun {
    private enum Phase { SUMMON, READY, FIRE, WAIT }

    private final int summonTicks = i("summon-ticks", 70), readyMax = i("ready-max-ticks", 500), fireTicks = i("fire-ticks", 300);
    private final int perTick = i("swords-per-tick", 3), maxAlive = i("max-alive", 80), wallRings = i("wall-rings", 6);
    private final double wallDist = d("wall-distance", 12), wallH = d("wall-height", 9), wallR = d("wall-radius", 18);
    private final double range = d("range", 80), spread = d("spread", 14), speed = d("speed", 3.0), scale = d("sword-scale", 4);
    private final double damage = d("damage", 70), impactR = d("impact-radius", 5), craterR = d("crater-radius", 2.4);
    private final int restoreDelay = i("restore-delay-ticks", 200);

    private final RingFx[] wall;
    private final RingFx top;
    private final FlyingSwords swords;
    private final Location wc;
    private final double yaw;
    private Phase phase = Phase.SUMMON;
    private int phaseAge;
    private Location aim;

    public BabylonRun(GodWandPlugin plugin, Player p) {
        super(plugin, p, SkillId.BABYLON_SWORD_BARRAGE);
        Vector f = p.getEyeLocation().getDirection().setY(0);
        if (f.lengthSquared() < 1e-4) f = new Vector(0, 0, 1);
        f.normalize();
        // vòm nằm phía SAU người chơi nhìn về phía trước? -> đặt trước mặt, cao, quay mặt về người chơi
        wc = p.getLocation().add(f.clone().multiply(-wallDist * 0.3)).add(0, wallH, 0);
        yaw = Math.atan2(f.getX(), f.getZ());
        Location at = p.getLocation();
        wall = new RingFx[wallRings];
        for (int k = 0; k < wallRings; k++)
            wall[k] = new RingFx(scope, pc(28), 0.18f, Bukkit.createBlockData(k % 2 == 0 ? Material.GOLD_BLOCK : Material.YELLOW_CONCRETE), at);
        top = new RingFx(scope, pc(36), 0.22f, Bukkit.createBlockData(Material.GOLD_BLOCK), at);
        swords = new FlyingSwords(scope, world, Material.GOLDEN_SWORD);
        aim = target(range);
        sound(at, Sound.BLOCK_END_PORTAL_SPAWN, 3f, 1.6f);
    }

    @Override public boolean acceptsInput() { return phase == Phase.READY || (phase == Phase.SUMMON && phaseAge > summonTicks * 0.6); }

    @Override
    public void onUse() {
        if (phase == Phase.FIRE || phase == Phase.WAIT) return;
        phase = Phase.FIRE; phaseAge = 0;
        sound(wc, Sound.ENTITY_WARDEN_SONIC_BOOM, 3f, 1.5f);
    }

    @Override protected void onEnd(boolean cancelled) { finishTerrain(bl -> { }); }

    @Override
    protected boolean onTick() {
        phaseAge++;
        if (age > 8 && player.isSneaking()) return true;
        switch (phase) {
            case SUMMON -> {
                draw(Math.min(1, phaseAge / (double) summonTicks));
                if (phaseAge >= summonTicks) {
                    phase = Phase.READY; phaseAge = 0;
                    player.sendActionBar(Component.text("Right-click to unleash the swords | Sneak to stop the spell", NamedTextColor.GOLD));
                }
            }
            case READY -> { draw(1); if (phaseAge >= readyMax) return true; }
            case FIRE -> {
                draw(1);
                if (phaseAge <= fireTicks) fire();
                if (phaseAge == fireTicks / 2 - 1) screenFlash(player.getLocation(), 60, 0xFFFFFF, 3, 3);
                if (phaseAge == fireTicks / 2 + 3) screenFlash(player.getLocation(), 60, 0x000000, 3, 3);
                swords.tick(this::impact, true);
                if (phaseAge > fireTicks && swords.size() == 0) { swords.clear(); scope.clear(); phase = Phase.WAIT; phaseAge = 0; }
            }
            case WAIT -> { return phaseAge >= restoreWait(restoreDelay); }
        }
        return false;
    }

    private void draw(double p) {
        double e = Util.easeOut(p), rot = age * 0.03;
        for (int k = 0; k < wall.length; k++) {
            double r = wallR * (k + 1) / wall.length * e;
            wall[k].update(wc, r, rot * (k % 2 == 0 ? 1 : -1), Math.PI / 2, yaw, 0.18f, 2);
        }
        top.update(player.getLocation().add(0, wallH + wallR * 0.7, 0), wallR * 0.6 * e, -rot, 0, 0, 0.22f, 2);
        if (age % 2 == 0) for (int k = 0; k < pc(30); k++) {
            double a = rot + k * Util.TAU / pc(30);
            Fx.dustT(RingFx.point(wc, wallR * e, a, Math.PI / 2, yaw), Color.fromRGB(255, 240, 150), Color.fromRGB(255, 170, 30), 1.4f, 1, 0.04);
        }
        if (age % 5 == 0) world.spawnParticle(Particle.END_ROD, wc, pc(5), wallR * .5, wallR * .5, wallR * .5, 0.02, null, true);
    }

    private void fire() {
        if (phaseAge % 3 == 0) aim = target(range);
        for (int n = 0; n < perTick && swords.size() < maxAlive; n++) {
            double a = Util.rnd() * Util.TAU, r = wallR * Math.sqrt(Util.rnd());
            Location from = RingFx.point(wc, r, a, Math.PI / 2, yaw);
            double ra = Util.rnd() * Util.TAU, rr = spread * Math.sqrt(Util.rnd());
            Location to = aim.clone().add(Math.cos(ra) * rr, 0, Math.sin(ra) * rr);
            Vector v = to.toVector().subtract(from.toVector());
            if (v.lengthSquared() < 1) continue;
            if (!swords.spawn(from, v.normalize().multiply(speed), (float) scale, 24)) break;
        }
        if (phaseAge % 3 == 0) sound(wc, Sound.ITEM_TRIDENT_THROW, 1.5f, (float) Util.rnd(1.3, 1.9));
    }

    private void impact(FlyingSwords.Sword s, Location c) {
        damageArea(c, impactR, damage, 1.5, true);
        if (Util.rnd() < 0.6) terrain.carve(sphereSolid(c, craterR, 0.8), rem -> {
            if (Util.rnd() < 0.1) swarm.debris(rem.block().getLocation().add(.5, .5, .5), rem.data(),
                    debrisVelocity(c, rem.block().getLocation(), 0.8, 0.9), 26);
        });
        world.spawnParticle(Particle.END_ROD, c, pc(10), 1, .5, 1, 0.14, null, true);
        Fx.dustT(c, Color.fromRGB(255, 240, 150), Color.fromRGB(255, 160, 30), 2.0f, pc(8), 0.9);
        if (Util.rnd() < 0.4) sound(c, Sound.ENTITY_GENERIC_EXPLODE, 1f, 1.7f);
    }
}
