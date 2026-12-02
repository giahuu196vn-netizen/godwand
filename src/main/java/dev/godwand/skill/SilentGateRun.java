package dev.godwand.skill;

import dev.godwand.GodWandPlugin;
import dev.godwand.core.Fx;
import dev.godwand.core.RingFx;
import dev.godwand.core.Util;
import dev.godwand.wand.SkillId;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.*;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Silent Gate (video 5514/5518): cổng ma pháp xanh ngọc khổng lồ trên trời, chuột phải ra lệnh để cổng bắn
 * mưa tia sáng xuống vùng đang nhìn (mặc định 15s).
 */
public final class SilentGateRun extends SkillRun {
    private enum Phase { SUMMON, READY, FIRE, WAIT }

    private static final class Laser {
        BlockDisplay d;
        Location a, b;
        int age;
    }

    private final int summonTicks = i("summon-ticks", 60), readyMax = i("ready-max-ticks", 400), fireTicks = i("fire-ticks", 300);
    private final double gateR = d("gate-radius", 14), gateDist = d("gate-distance", 24), gateH = d("gate-height", 28);
    private final double range = d("range", 80), spread = d("spread", 22);
    private final int perTick = i("beams-per-tick", 3), beamLife = i("beam-life-ticks", 5), maxAlive = i("max-alive", 60);
    private final double damage = d("damage", 70), impactR = d("impact-radius", 5), craterR = d("crater-radius", 2.8);
    private final int restoreDelay = i("restore-delay-ticks", 200);

    private final BlockData cyan = Bukkit.createBlockData(Material.CYAN_CONCRETE);
    private final BlockData light = Bukkit.createBlockData(Material.LIGHT_BLUE_CONCRETE);
    private final BlockData white = Bukkit.createBlockData(Material.WHITE_CONCRETE);
    private final Location gate;
    private final double yaw;
    private final RingFx outer, mid, inner, ground;
    private final BlockDisplay[] star = new BlockDisplay[6];
    private final BlockDisplay pillar;
    private final List<Laser> lasers = new ArrayList<>();
    private Phase phase = Phase.SUMMON;
    private int phaseAge;
    private Location aim;

    public SilentGateRun(GodWandPlugin plugin, Player p) {
        super(plugin, p, SkillId.SILENT_GATE);
        Location eye = p.getLocation();
        org.bukkit.util.Vector f = p.getEyeLocation().getDirection().setY(0);
        if (f.lengthSquared() < 1e-4) f = new org.bukkit.util.Vector(0, 0, 1);
        f.normalize();
        gate = eye.clone().add(f.clone().multiply(gateDist)).add(0, gateH, 0);
        yaw = Math.atan2(f.getX(), f.getZ());
        outer = new RingFx(scope, 40, 0.3f, cyan, gate);
        mid = new RingFx(scope, 32, 0.22f, light, gate);
        inner = new RingFx(scope, 24, 0.16f, white, gate);
        ground = new RingFx(scope, 32, 0.16f, light, eye);
        for (int k = 0; k < 6; k++) star[k] = Fx.beam(scope, gate, gate.clone().add(0.1, 0, 0), 0.16f, k % 2 == 0 ? white : light);
        pillar = Fx.bright(Fx.beam(scope, gate, gate.clone().add(0, 1, 0), 0.1f, white));
        aim = target(range);
        sound(eye, Sound.BLOCK_END_PORTAL_SPAWN, 3f, 1.4f);
        sound(gate, Sound.BLOCK_BEACON_POWER_SELECT, 3f, 1.0f);
    }

    @Override public boolean acceptsInput() { return phase == Phase.READY || (phase == Phase.SUMMON && phaseAge > summonTicks * 0.6); }

    @Override
    public void onUse() {
        if (phase == Phase.FIRE || phase == Phase.WAIT) return;
        phase = Phase.FIRE; phaseAge = 0;
        sound(gate, Sound.ENTITY_WARDEN_SONIC_BOOM, 3f, 1.4f);
        shake(gate, 80, 0.5f, 14);
    }

    @Override protected void onEnd(boolean cancelled) { finishTerrain(bl -> { }); }

    @Override
    protected boolean onTick() {
        phaseAge++;
        switch (phase) {
            case SUMMON -> {
                drawGate(Math.min(1, phaseAge / (double) summonTicks));
                if (phaseAge >= summonTicks) {
                    phase = Phase.READY; phaseAge = 0;
                    player.sendActionBar(Component.text("Chuột phải để ra lệnh cho cổng", NamedTextColor.AQUA));
                }
            }
            case READY -> { drawGate(1); if (phaseAge >= readyMax) return true; }
            case FIRE -> {
                drawGate(1);
                if (phaseAge <= fireTicks) fire();
                updateLasers();
                if (phaseAge % 20 == 0) player.sendActionBar(Component.text("Silent Gate: " + Math.max(0, (fireTicks - phaseAge) / 20) + "s", NamedTextColor.AQUA));
                if (phaseAge > fireTicks && lasers.isEmpty()) { scope.clear(); phase = Phase.WAIT; phaseAge = 0; }
            }
            case WAIT -> { return phaseAge >= restoreWait(restoreDelay); }
        }
        return false;
    }

    private void drawGate(double p) {
        double e = Util.easeOut(p), rot = age * 0.04;
        outer.update(gate, gateR * e, rot * 0.5, Math.PI / 2, yaw, 0.3f, 2);
        mid.update(gate, gateR * 0.76 * e, -rot, Math.PI / 2, yaw, 0.22f, 2);
        inner.update(gate, gateR * 0.45 * e, rot * 2, Math.PI / 2, yaw, 0.16f, 2);
        double hr = gateR * 0.76 * e;
        for (int t = 0; t < 2; t++) for (int k = 0; k < 3; k++) {
            double base = rot * (t == 0 ? 1 : -1) * 0.5 + (t == 0 ? 0 : Math.PI / 3);
            Location p0 = RingFx.point(gate, hr, base + k * Util.TAU / 3, Math.PI / 2, yaw);
            Location p1 = RingFx.point(gate, hr, base + (k + 1) * Util.TAU / 3, Math.PI / 2, yaw);
            Fx.updateBeam(star[t * 3 + k], p0, p1, 0.16f, 2);
        }
        if (phaseAge < 40 || phase != Phase.SUMMON) Fx.updateBeam(pillar, gate, gate.clone().add(0, 90 * e, 0), (float) (0.8 * (1 - Math.min(1, phaseAge / 50.0)) + 0.1), 2);
        if (age % 2 == 0) for (int k = 0; k < 40; k++)
            Fx.dustT(RingFx.point(gate, gateR * e, rot + k * Util.TAU / 40, Math.PI / 2, yaw), Color.fromRGB(120, 255, 235), Color.fromRGB(40, 150, 255), 1.5f, 1, 0.03);
        if (age % 3 == 0) world.spawnParticle(Particle.END_ROD, gate, 4, gateR * .5, gateR * .5, gateR * .5, 0.02, null, true);
        double gr = phase == Phase.FIRE ? spread : spread * 0.6;
        ground.update(aim.clone().add(0, 0.2, 0), gr * e, -rot, 0, 0, 0.16f, 2);
        if (age % 10 == 0 && phase != Phase.FIRE) aim = target(range);
        if (age % 12 == 0) sound(gate, Sound.BLOCK_BEACON_AMBIENT, 2f, 1.3f);
    }

    private void fire() {
        if (phaseAge % 3 == 0) aim = target(range);
        for (int n = 0; n < perTick && lasers.size() < maxAlive; n++) {
            double ga = Util.rnd() * Util.TAU, gr = gateR * 0.9 * Math.sqrt(Util.rnd());
            Location a = RingFx.point(gate, gr, ga, Math.PI / 2, yaw);
            double ra = Util.rnd() * Util.TAU, rr = spread * Math.sqrt(Util.rnd());
            Location b = aim.clone().add(Math.cos(ra) * rr, 0, Math.sin(ra) * rr);
            b.setY(groundY(b.getBlockX(), b.getBlockZ()) + 1);
            Laser l = new Laser();
            l.a = a; l.b = b;
            l.d = Fx.bright(Fx.beam(scope, a, b, 0.7f, n % 3 == 0 ? white : light));
            if (l.d == null) break;
            lasers.add(l);
            hit(b);
        }
        if (phaseAge % 4 == 0) sound(gate, Sound.ENTITY_BREEZE_SHOOT, 2f, (float) Util.rnd(0.8, 1.4));
    }

    private void hit(Location b) {
        if (!world.isChunkLoaded(b.getBlockX() >> 4, b.getBlockZ() >> 4)) return;
        damageArea(b, impactR, damage, 1.4, true);
        if (Util.rnd() < 0.5) terrain.carve(sphereSolid(b.clone().add(0, -0.5, 0), craterR, 0.7), rem -> {
            if (Util.rnd() < 0.1) swarm.debris(rem.block().getLocation().add(.5, .5, .5), rem.data(),
                    debrisVelocity(b, rem.block().getLocation(), 0.8, 0.9), 26);
        });
        world.spawnParticle(Particle.END_ROD, b, 10, 1, .5, 1, 0.12, null, true);
        Fx.dustT(b, Color.fromRGB(150, 255, 240), Color.fromRGB(40, 160, 255), 2.0f, 8, 0.9);
        if (Util.rnd() < 0.3) world.spawnParticle(Particle.EXPLOSION, b, 1, 0, 0, 0, 0, null, true);
        if (Util.rnd() < 0.4) sound(b, Sound.ENTITY_GENERIC_EXPLODE, 1f, 1.6f);
    }

    private void updateLasers() {
        for (Iterator<Laser> it = lasers.iterator(); it.hasNext(); ) {
            Laser l = it.next();
            l.age++;
            if (l.age >= beamLife) { scope.remove(l.d); it.remove(); continue; }
            float w = (float) (0.7 * (1 - l.age / (double) beamLife) + 0.05);
            Fx.updateBeam(l.d, l.a, l.b, w, 1);
        }
    }
}
