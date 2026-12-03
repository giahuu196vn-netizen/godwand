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
import org.bukkit.util.Vector;
import org.joml.Quaternionf;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Heavenly Judgment (4 pha):
 *  1 GATE   : vòng ma pháp dưới chân, tia xanh ngọc bắn chéo lên trời mở vòng khổng lồ.
 *  2 ANGEL  : khối ánh sáng trắng-xanh có đôi cánh lớn hạ xuống từ tâm vòng.
 *  3 RAIN   : nhiều vòng xanh ngọc trên trời, vòng vàng dưới đất, hàng loạt cột/tia sáng đánh xuống vùng nhắm.
 *  4 WITHDRAW: mọi thứ thu nhỏ rồi biến mất.
 */
public final class HeavenlyRun extends SkillRun {
    private enum Phase { GATE, ANGEL, RAIN, WITHDRAW, WAIT }

    private static final class Ray { BlockDisplay d; Location a, b; int age; }

    private final int gateTicks = i("gate-ticks", 160), angelTicks = i("angel-ticks", 100), rainTicks = i("rain-ticks", 400), withdrawTicks = i("withdraw-ticks", 120);
    private final double gateR = d("gate-radius", 16), gateDist = d("gate-distance", 26), gateH = d("gate-height", 32);
    private final double range = d("range", 90), spread = d("spread", 24), skyRing = d("sky-ring-radius", 10);
    private final int perTick = i("beams-per-tick", 3), beamLife = i("beam-life-ticks", 6), maxAlive = i("max-alive", 40), skyRings = i("sky-rings", 5);
    private final double damage = d("damage", 90), impactR = d("impact-radius", 5.5), craterR = d("crater-radius", 2.8);
    private final int restoreDelay = i("restore-delay-ticks", 200);

    private final BlockData cyan = Bukkit.createBlockData(Material.CYAN_CONCRETE), light = Bukkit.createBlockData(Material.LIGHT_BLUE_CONCRETE);
    private final BlockData white = Bukkit.createBlockData(Material.WHITE_CONCRETE), yellow = Bukkit.createBlockData(Material.YELLOW_CONCRETE);
    private final Location gate, feet;
    private final double yaw;
    private final RingFx gOuter, gMid, gInner, groundBig, groundY1, groundY2;
    private final RingFx[] sky;
    private final BlockDisplay[] star = new BlockDisplay[6];
    private final BlockDisplay diag, body;
    private final BlockDisplay[][] wing = new BlockDisplay[2][8 * 4];
    private final List<Ray> rays = new ArrayList<>();
    private final Vector[] skyOff;
    private Phase phase = Phase.GATE;
    private int phaseAge;
    private Location aim;

    public HeavenlyRun(GodWandPlugin plugin, Player p) {
        super(plugin, p, SkillId.HEAVENLY_JUDGMENT);
        feet = p.getLocation().clone();
        Vector f = p.getEyeLocation().getDirection().setY(0);
        if (f.lengthSquared() < 1e-4) f = new Vector(0, 0, 1);
        f.normalize();
        gate = feet.clone().add(f.clone().multiply(gateDist)).add(0, gateH, 0);
        yaw = Math.atan2(f.getX(), f.getZ());
        gOuter = new RingFx(scope, pc(40), 0.3f, cyan, gate);
        gMid = new RingFx(scope, pc(32), 0.22f, light, gate);
        gInner = new RingFx(scope, pc(24), 0.16f, white, gate);
        groundBig = new RingFx(scope, pc(32), 0.22f, cyan, feet);
        groundY1 = new RingFx(scope, pc(28), 0.18f, yellow, feet);
        groundY2 = new RingFx(scope, pc(20), 0.14f, yellow, feet);
        for (int k = 0; k < 6; k++) star[k] = Fx.beam(scope, gate, gate.clone().add(0.1, 0, 0), 0.16f, k % 2 == 0 ? white : light);
        diag = Fx.bright(Fx.beam(scope, feet, feet.clone().add(0, 1, 0), 0.1f, white));
        body = Fx.bright(Fx.block(scope, gate, Bukkit.createBlockData(Material.QUARTZ_PILLAR), 0.1f, 0.1f, 0.1f, new Quaternionf(), 2));
        for (int s = 0; s < 2; s++) for (int k = 0; k < wing[s].length; k++)
            wing[s][k] = Fx.bright(Fx.block(scope, gate, k % 3 == 0 ? light : white, 0.1f, 0.1f, 0.1f, new Quaternionf(), 2));
        sky = new RingFx[pc(skyRings)];
        skyOff = new Vector[sky.length];
        for (int k = 0; k < sky.length; k++) {
            sky[k] = new RingFx(scope, pc(24), 0.2f, k % 2 == 0 ? cyan : light, gate);
            double a = Util.rnd() * Util.TAU, r = Util.rnd(12, 34);
            skyOff[k] = new Vector(Math.cos(a) * r, Util.rnd(-6, 12), Math.sin(a) * r);
        }
        aim = target(range);
        sound(feet, Sound.BLOCK_END_PORTAL_SPAWN, 3f, 1.5f);
    }

    @Override protected void onEnd(boolean cancelled) {
        for (Player p : playersNear(feet, 200)) p.resetPlayerTime();
        finishTerrain(bl -> { });
    }

    @Override
    protected boolean onTick() {
        phaseAge++;
        if (age > 8 && player.isSneaking()) return true;
        switch (phase) {
            case GATE -> {
                double p = Math.min(1, phaseAge / (double) gateTicks);
                drawGround(p); drawGate(Util.easeOut(p), 1);
                float w = (float) (0.9 * (1 - Math.min(1, phaseAge / 40.0)) + 0.08);
                Fx.updateBeam(diag, feet, gate, w, 2);
                if (age % 10 == 0) darken(feet, 160, 16000);
                if (phaseAge >= gateTicks) { phase = Phase.ANGEL; phaseAge = 0; }
            }
            case ANGEL -> {
                double p = Math.min(1, phaseAge / (double) angelTicks);
                drawGround(1); drawGate(1, 1); drawAngel(Util.easeOut(p), 1);
                if (phaseAge >= angelTicks) { phase = Phase.RAIN; phaseAge = 0; player.sendActionBar(Component.text("Thiên phủ giáng xuống...", NamedTextColor.AQUA)); }
            }
            case RAIN -> {
                drawGround(1); drawGate(1, 1); drawAngel(1, 1); drawSky(1);
                if (phaseAge % 3 == 0) aim = target(range);
                fire();
                if (phaseAge % 20 == 0) player.sendActionBar(Component.text("Heavenly Judgment: " + Math.max(0, (rainTicks - phaseAge) / 20) + "s", NamedTextColor.AQUA));
                if (phaseAge >= rainTicks) { phase = Phase.WITHDRAW; phaseAge = 0; }
            }
            case WITHDRAW -> {
                double k = 1 - phaseAge / (double) withdrawTicks;
                drawGround(Math.max(0.01, k)); drawGate(Math.max(0.01, k), k); drawAngel(Math.max(0.01, k), k); drawSky(Math.max(0.01, k));
                if (phaseAge >= withdrawTicks && rays.isEmpty()) { scope.clear(); rays.clear(); phase = Phase.WAIT; phaseAge = 0; for (Player p : playersNear(feet, 200)) p.resetPlayerTime(); }
            }
            case WAIT -> { return phaseAge >= restoreWait(restoreDelay); }
        }
        updateRays();
        return false;
    }

    private void drawGround(double p) {
        double e = Util.easeOut(p), rot = age * 0.04;
        Location pl = player.getLocation().add(0, 0.08, 0);
        groundBig.update(pl, 12 * e, rot * 0.5, 0, 0, 0.22f, 2);
        groundY1.update(pl, 8 * e, -rot, 0, 0, 0.18f, 2);
        groundY2.update(pl, 4.5 * e, rot * 1.6, 0, 0, 0.14f, 2);
        if (age % 3 == 0) for (int k = 0; k < pc(20); k++) {
            double a = rot + k * Util.TAU / pc(20);
            Fx.dustT(pl.clone().add(Math.cos(a) * 8 * e, 0.1, Math.sin(a) * 8 * e), Color.fromRGB(255, 240, 120), Color.fromRGB(255, 190, 40), 1.3f, 1, 0.03);
        }
    }

    private void drawGate(double e, double fade) {
        double rot = age * 0.04;
        gOuter.update(gate, gateR * e, rot * 0.5, Math.PI / 2, yaw, 0.3f, 2);
        gMid.update(gate, gateR * 0.76 * e, -rot, Math.PI / 2, yaw, 0.22f, 2);
        gInner.update(gate, gateR * 0.45 * e, rot * 2, Math.PI / 2, yaw, 0.16f, 2);
        double hr = gateR * 0.76 * e;
        for (int t = 0; t < 2; t++) for (int k = 0; k < 3; k++) {
            double base = rot * (t == 0 ? 1 : -1) * 0.5 + (t == 0 ? 0 : Math.PI / 3);
            Fx.updateBeam(star[t * 3 + k], RingFx.point(gate, hr, base + k * Util.TAU / 3, Math.PI / 2, yaw),
                    RingFx.point(gate, hr, base + (k + 1) * Util.TAU / 3, Math.PI / 2, yaw), 0.16f, 2);
        }
        if (age % 2 == 0) for (int k = 0; k < pc(36); k++)
            Fx.dustT(RingFx.point(gate, gateR * e, rot + k * Util.TAU / pc(36), Math.PI / 2, yaw), Color.fromRGB(120, 255, 235), Color.fromRGB(40, 150, 255), 1.5f, 1, 0.03);
        if (age % 12 == 0) sound(gate, Sound.BLOCK_BEACON_AMBIENT, 2f, 1.3f);
    }

    /** Khối ánh sáng có cánh: thân thạch anh + 2 cánh x 8 nan x 4 khối. */
    private void drawAngel(double e, double fade) {
        Location c = gate.clone().add(0, -gateR * 0.2 - 8 * e, 0);
        Fx.boxYaw(body, c, (float) (3 * fade), (float) (7 * fade), (float) (3 * fade), (float) (yaw + age * 0.02), 2);
        double flap = Math.sin(age * 0.12) * 0.15;
        Vector side = new Vector(Math.cos(yaw), 0, -Math.sin(yaw));
        for (int s = 0; s < 2; s++) {
            double sg = s == 0 ? 1 : -1;
            for (int f = 0; f < 8; f++) {
                double u = f / 7.0, th = Math.toRadians(80) - u * Math.toRadians(120) + flap;
                Vector dir = side.clone().multiply(sg * Math.cos(th)).add(new Vector(0, Math.sin(th), 0));
                double len = (4 + 8 * Math.sin(Math.PI * (0.2 + 0.8 * u))) * e * fade;
                for (int j = 0; j < 4; j++) {
                    double dist = 1.5 + j * len / 4;
                    float sz = (float) Math.max(0.2, (1.2 - j * 0.25) * fade);
                    Fx.boxYaw(wing[s][f * 4 + j], c.clone().add(0, 1.5, 0).add(dir.clone().multiply(dist)), sz, sz, sz, (float) yaw, 2);
                }
            }
        }
        if (age % 3 == 0) world.spawnParticle(Particle.END_ROD, c, pc(8), 5 * fade, 4 * fade, 5 * fade, 0.03, null, true);
    }

    private void drawSky(double fade) {
        for (int k = 0; k < sky.length; k++) {
            Location c = gate.clone().add(skyOff[k]);
            sky[k].update(c, skyRing * fade + 0.1, age * 0.05 * (k % 2 == 0 ? 1 : -1), (k % 3) * 0.5, k + age * 0.01, 0.2f, 2);
        }
    }

    private void fire() {
        for (int n = 0; n < pc(perTick) && rays.size() < maxAlive; n++) {
            double ra = Util.rnd() * Util.TAU, rr = spread * Math.sqrt(Util.rnd());
            Location b = aim.clone().add(Math.cos(ra) * rr, 0, Math.sin(ra) * rr);
            b.setY(groundY(b.getBlockX(), b.getBlockZ()) + 1);
            Location a = b.clone().add(Util.rnd(-6, 6), 70 + Util.rnd() * 20, Util.rnd(-6, 6));
            Ray r = new Ray();
            r.a = a; r.b = b;
            r.d = Fx.bright(Fx.beam(scope, a, b, 1.1f, n % 3 == 0 ? white : light));
            if (r.d == null) break;
            rays.add(r);
            hit(b);
        }
        if (phaseAge % 4 == 0) sound(aim, Sound.ENTITY_BREEZE_SHOOT, 2f, (float) Util.rnd(0.8, 1.4));
    }

    private void hit(Location b) {
        if (!world.isChunkLoaded(b.getBlockX() >> 4, b.getBlockZ() >> 4)) return;
        damageArea(b, impactR, damage, 1.8, true);
        if (Util.rnd() < 0.5) terrain.carve(sphereSolid(b.clone().add(0, -0.5, 0), craterR, 0.7), rem -> {
            if (Util.rnd() < 0.1) swarm.debris(rem.block().getLocation().add(.5, .5, .5), rem.data(), debrisVelocity(b, rem.block().getLocation(), 0.8, 0.9), 26);
        });
        world.spawnParticle(Particle.END_ROD, b, pc(10), 1, .5, 1, 0.12, null, true);
        Fx.dustT(b, Color.fromRGB(150, 255, 240), Color.fromRGB(40, 160, 255), 2.0f, pc(8), 0.9);
        if (Util.rnd() < 0.4) sound(b, Sound.ENTITY_GENERIC_EXPLODE, 1f, 1.6f);
    }

    private void updateRays() {
        for (Iterator<Ray> it = rays.iterator(); it.hasNext(); ) {
            Ray r = it.next();
            r.age++;
            if (r.age >= beamLife) { scope.remove(r.d); it.remove(); continue; }
            Fx.updateBeam(r.d, r.a, r.b, (float) (1.1 * (1 - r.age / (double) beamLife) + 0.05), 1);
        }
    }
}
