package dev.godwand.skill;

import dev.godwand.GodWandPlugin;
import dev.godwand.core.Fx;
import dev.godwand.core.Util;
import dev.godwand.wand.SkillId;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.title.Title;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * I am Atomic - 3 pha:
 *  CAST   : vòng ma pháp tím + rune, tia sáng lan trên đất & trời, cột năng lượng dâng, trời chuyển tím.
 *  CLIMAX : (chờ chuột phải để thả) cột sáng khổng lồ + hình chóp tia bắn thẳng lên trời, rung màn hình, hố khổng lồ mở rộng.
 *  AFTER  : mạng lưới tia/vòng toả từ tâm theo địa hình, cột trung tâm tồn tại vài giây rồi tan; sau đó (tuỳ chọn) hoàn trả địa hình.
 */
public final class AtomicRun extends SkillRun {
    private enum Phase { CAST, HOLD, CLIMAX, AFTER, WAIT }

    private final int castTicks = i("cast-ticks", 90), holdMax = i("hold-max-ticks", 140), climaxTicks = i("climax-ticks", 40);
    private final int afterTicks = i("aftermath-ticks", 140), restoreDelay = i("restore-delay-ticks", 400);
    private final boolean requireRelease = b("require-release", true), freeze = b("freeze-player", true);
    private final double ringR = d("ring-radius", 8.0), rayLen = d("ground-ray-length", 42), skyH = d("sky-height", 90);
    private final int groundRays = i("ground-ray-count", 28), skyRays = i("sky-ray-count", 16);
    private final double colR = d("column-radius", 2.0), beamMax = d("beam-radius-max", 9.0);
    private final double craterR = d("crater-radius", 30), craterDepth = d("crater-depth", 14);
    private final double damage = d("damage", 100), damageR = d("damage-radius", 55);
    private final List<Double> webRings = cfg.getDoubleList("web-rings");

    private static final String[] RUNES = {"ᚠ", "ᚦ", "ᚨ", "ᚱ", "ᚲ", "ᚷ", "ᚹ", "ᛇ"};
    private final BlockData purple = Bukkit.createBlockData(Material.PURPLE_CONCRETE);
    private final BlockData magenta = Bukkit.createBlockData(Material.MAGENTA_CONCRETE);
    private final BlockData glass = Bukkit.createBlockData(Material.PURPLE_STAINED_GLASS);
    private final BlockData white = Bukkit.createBlockData(Material.WHITE_CONCRETE);

    private final Location center;
    private final BlockDisplay[] ringA = new BlockDisplay[24], ringB = new BlockDisplay[24];
    private final TextDisplay[] runes = new TextDisplay[RUNES.length];
    private final BlockDisplay[] gRays, sRays, pyramid = new BlockDisplay[10];
    private final Vector[] skyDirs;
    private BlockDisplay column, coreBeam;
    private Phase phase = Phase.CAST;
    private int phaseAge;
    private boolean released;
    private double[][] webHeights;           // [tia][mẫu]
    private double[][] ringHeights;
    private final List<PotionEffectType> applied = new ArrayList<>();

    public AtomicRun(GodWandPlugin plugin, Player p) {
        super(plugin, p, SkillId.I_AM_ATOMIC);
        center = new Location(world, p.getLocation().getBlockX() + .5, p.getLocation().getBlockY(), p.getLocation().getBlockZ() + .5);
        gRays = new BlockDisplay[groundRays];
        sRays = new BlockDisplay[skyRays];
        skyDirs = new Vector[skyRays];
        for (int k = 0; k < skyRays; k++) {
            double az = k * Util.TAU / skyRays + Util.rnd() * 0.3, el = Math.toRadians(Util.rnd(18, 78));
            skyDirs[k] = new Vector(Math.cos(az) * Math.cos(el), Math.sin(el), Math.sin(az) * Math.cos(el));
        }
        Location flat = center.clone().add(0, 0.06, 0);
        for (int k = 0; k < 24; k++) { ringA[k] = Fx.beam(scope, flat, flat.clone().add(0.1, 0, 0.1), 0.2f, purple); ringB[k] = Fx.beam(scope, flat, flat.clone().add(0.1, 0, 0.1), 0.14f, magenta); }
        for (int k = 0; k < groundRays; k++) gRays[k] = Fx.beam(scope, flat, flat.clone().add(0.1, 0, 0.1), 0.22f, k % 2 == 0 ? purple : magenta);
        for (int k = 0; k < skyRays; k++) sRays[k] = Fx.beam(scope, flat, flat.clone().add(0.1, 0.1, 0), 0.3f, magenta);
        for (int k = 0; k < runes.length; k++) runes[k] = Fx.flatText(scope, flat, RUNES[k], TextColor.color(0xE6A8FF), 4f, 0);
        column = Fx.bright(Fx.block(scope, center, glass, 0.1f, 0.1f, 0.1f, new org.joml.Quaternionf(), 1));
        coreBeam = Fx.bright(Fx.block(scope, center, white, 0.1f, 0.1f, 0.1f, new org.joml.Quaternionf(), 1));

        if (freeze) {
            p.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, castTicks + holdMax + 20, 7, false, false, false));
            p.addPotionEffect(new PotionEffect(PotionEffectType.JUMP_BOOST, castTicks + holdMax + 20, 200, false, false, false));
            applied.add(PotionEffectType.SLOWNESS); applied.add(PotionEffectType.JUMP_BOOST);
        }
        p.showTitle(Title.title(Component.text("I AM", TextColor.color(0xE6A8FF)), Component.empty(),
                Title.Times.times(Duration.ofMillis(200), Duration.ofMillis(1400), Duration.ofMillis(300))));
        sound(center, Sound.BLOCK_END_PORTAL_SPAWN, 3f, 0.6f);
        sound(center, Sound.ENTITY_ENDER_DRAGON_GROWL, 3f, 0.5f);
    }

    @Override public boolean acceptsInput() { return phase == Phase.HOLD || (phase == Phase.CAST && age > castTicks * 0.6); }

    @Override public void onUse() { released = true; }

    @Override
    protected boolean onTick() {
        phaseAge++;
        switch (phase) {
            case CAST -> cast();
            case HOLD -> hold();
            case CLIMAX -> climax();
            case AFTER -> after();
            case WAIT -> { return phaseAge >= restoreDelay; }
        }
        return false;
    }

    @Override
    protected void onEnd(boolean cancelled) {
        for (PotionEffectType t : applied) player.removePotionEffect(t);
        finishTerrain(bl -> { if (Util.rnd() < 0.04) world.spawnParticle(Particle.END_ROD, bl.getLocation().add(.5, 1, .5), 1, .2, .3, .2, 0.01, null, true); });
        for (Player p : playersNear(center, 160)) plugin.packetFx().resetFov(p);
    }

    // ---------------- hiển thị dùng chung ----------------
    private void drawCircle(double p) {
        double grow = Util.easeOut(Math.min(1, p * 2.5));
        double rotA = age * 0.05, rotB = -age * 0.07;
        for (int k = 0; k < 24; k++) {
            seg(ringA[k], ringR * grow, rotA, k, 24, 0.2f);
            seg(ringB[k], ringR * 0.62 * grow, rotB, k, 24, 0.14f);
        }
        for (int k = 0; k < runes.length; k++) {
            double a = -rotA * 1.3 + k * Util.TAU / runes.length;
            Location l = center.clone().add(Math.cos(a) * ringR * 0.81 * grow, 0.07, Math.sin(a) * ringR * 0.81 * grow);
            Fx.rotateFlatText(runes[k], l, (float) (4f * Math.max(0.1, grow)), (float) (-a + Math.PI / 2));
        }
        if (age % 2 == 0) for (int k = 0; k < 40; k++) {
            double a = k * Util.TAU / 40 + rotA;
            Fx.dust(center.clone().add(Math.cos(a) * ringR * grow, 0.15, Math.sin(a) * ringR * grow), 190, 80, 255, 1.3f, 1, 0.02);
        }
    }

    private void seg(BlockDisplay d, double r, double rot, int k, int n, float w) {
        double a0 = rot + k * Util.TAU / n, a1 = rot + (k + 1) * Util.TAU / n;
        Location a = center.clone().add(Math.cos(a0) * r, 0.06, Math.sin(a0) * r);
        Location b = center.clone().add(Math.cos(a1) * r, 0.06, Math.sin(a1) * r);
        Fx.updateBeam(d, a, b, w, 1);
    }

    private void drawColumn(double radius, double height, double pulse) {
        double r = radius * (1 + pulse);
        Fx.box(column, center.clone().add(0, height / 2, 0), (float) r, (float) height, (float) r, 2);
        Fx.box(coreBeam, center.clone().add(0, height / 2, 0), (float) (r * 0.45), (float) height, (float) (r * 0.45), 2);
    }

    private void drawRays(double groundP, double skyP) {
        Location o = center.clone().add(0, 0.12, 0);
        for (int k = 0; k < gRays.length; k++) {
            double a = k * Util.TAU / gRays.length + age * 0.004;
            Location end = o.clone().add(Math.cos(a) * rayLen * groundP, 0, Math.sin(a) * rayLen * groundP);
            Fx.updateBeam(gRays[k], o, end, 0.2f, 1);
        }
        Location so = center.clone().add(0, 1, 0);
        for (int k = 0; k < sRays.length; k++) {
            Location end = so.clone().add(skyDirs[k].clone().multiply(skyH * 0.75 * skyP));
            Fx.updateBeam(sRays[k], so, end, 0.28f, 1);
        }
        // đường tia bám địa hình bằng hạt
        if (age % 3 == 0) for (int k = 0; k < gRays.length; k += 2) {
            double a = k * Util.TAU / gRays.length;
            for (double dd = 2; dd < rayLen * groundP; dd += 2.5) {
                int x = (int) Math.floor(center.getX() + Math.cos(a) * dd), z = (int) Math.floor(center.getZ() + Math.sin(a) * dd);
                if (!world.isChunkLoaded(x >> 4, z >> 4)) continue;
                Fx.dust(new Location(world, x + .5, groundY(x, z) + 1.1, z + .5), 210, 110, 255, 1.4f, 1, 0.02);
            }
        }
    }

    /** Xoắn ốc hạt quanh cột sáng + tia sét nhỏ từ cột xuống đất. */
    private void columnFx(double radius, double height) {
        for (int s = 0; s < 3; s++) {
            for (int k = 0; k < 14; k++) {
                double u = k / 14.0, a = age * 0.25 + s * Util.TAU / 3 + u * 5;
                double y = ((age * 1.4 + u * height) % height);
                Fx.dustT(center.clone().add(Math.cos(a) * (radius + 1.2), y, Math.sin(a) * (radius + 1.2)),
                        Color.fromRGB(255, 170, 255), Color.fromRGB(120, 40, 255), 1.5f, 1, 0.02);
            }
        }
        if (age % 4 == 0) {
            double a = Util.rnd() * Util.TAU, r = Util.rnd(4, ringR * 1.4);
            Fx.bolt(center.clone().add(0, Util.rnd(8, 30), 0), center.clone().add(Math.cos(a) * r, 0.2, Math.sin(a) * r),
                    8, 2.0, Color.fromRGB(230, 150, 255), Color.WHITE);
        }
    }

    private void tintPlayers(int level) {
        for (Player p : playersNear(center, 140)) plugin.packetFx().tint(p, TextColor.color(0xA030FF), level, 2, 6, 6);
    }

    // ---------------- các pha ----------------
    private void cast() {
        double p = Math.min(1, age / (double) castTicks);
        drawCircle(p);
        drawRays(Util.easeOut(p), Util.easeOut(Math.max(0, p - 0.25) / 0.75));
        drawColumn(colR * Util.easeOut(p), skyH * Util.easeOut(Math.max(0, p - 0.2) / 0.8) + 0.1, 0);
        columnFx(colR, Math.max(3, skyH * Util.easeOut(Math.max(0, p - 0.2) / 0.8)));
        if (age > 20 && age % 10 == 0) darken(center, 150, 14000 + (long) (p * 6000));
        if (age % 6 == 0) tintPlayers(p > 0.7 ? 2 : p > 0.35 ? 1 : 0);
        if (age % 10 == 0) { sound(center, Sound.BLOCK_BEACON_POWER_SELECT, 3f, (float) (0.5 + p)); plugin.wand().setCharge(player, (int) (p * 100)); }
        if (age == castTicks / 2) player.showTitle(Title.title(Component.text("ATOMIC", TextColor.color(0xC04CFF)), Component.empty(),
                Title.Times.times(Duration.ofMillis(100), Duration.ofMillis(1500), Duration.ofMillis(300))));
        if (age % 4 == 0) shake(center, 60, (float) (0.1 + p * 0.4), 4);
        if (age >= castTicks) {
            phase = Phase.HOLD; phaseAge = 0;
            if (!requireRelease) released = true;
            player.sendActionBar(Component.text("Chuột phải để giải phóng!", NamedTextColor.LIGHT_PURPLE));
        }
    }

    private void hold() {
        double pulse = 0.08 * Math.sin(phaseAge * 0.5);
        drawCircle(1);
        drawRays(1, 1);
        drawColumn(colR, skyH, pulse);
        columnFx(colR, Math.min(skyH, 50));
        if (phaseAge % 20 == 5) wave(center, ringR * 1.8, 16, 0.25f, Material.PURPLE_CONCRETE);
        if (phaseAge % 10 == 0) darken(center, 150, 20000);
        if (phaseAge % 5 == 0) shake(center, 60, 0.5f, 4);
        if (phaseAge % 12 == 0) sound(center, Sound.BLOCK_BEACON_AMBIENT, 3f, 0.6f);
        if (released || phaseAge >= holdMax) ignite();
    }

    private void ignite() {
        phase = Phase.CLIMAX;
        phaseAge = 0;
        for (int k = 0; k < pyramid.length; k++) pyramid[k] = Fx.bright(Fx.beam(scope, center, center.clone().add(0, 1, 0), 0.8f, k % 2 == 0 ? white : magenta));
        // hố khổng lồ, mở rộng từ tâm ra ngoài (đã xếp gần -> xa)
        Location bowl = center.clone().add(0, craterR * 0.55 - craterDepth, 0);
        List<Block> blocks = sphereSolid(bowl, craterR, craterDepth / craterR);
        blocks.removeIf(b -> b.getY() < center.getBlockY() - craterDepth);
        terrain.carve(blocks, rem -> {
            if (Util.rnd() < 0.05) swarm.debris(rem.block().getLocation().add(.5, .5, .5), rem.data(),
                    debrisVelocity(center, rem.block().getLocation(), 1.6, 1.6), 50);
        });
        damageArea(center, damageR, damage, 3.5, true);
        wave(center, 62, 40, 1.0f, Material.WHITE_CONCRETE);
        wave(center, 48, 34, 0.7f, Material.MAGENTA_CONCRETE);
        wave(center, 34, 28, 0.5f, Material.PURPLE_CONCRETE);
        for (int k = 0; k < 6; k++) {
            double a = k * Util.TAU / 6;
            world.strikeLightningEffect(center.clone().add(Math.cos(a) * 14, 0, Math.sin(a) * 14));
        }
        sound(center, Sound.ENTITY_GENERIC_EXPLODE, 5f, 0.5f);
        sound(center, Sound.ENTITY_WARDEN_SONIC_BOOM, 5f, 0.5f);
        sound(center, Sound.ENTITY_LIGHTNING_BOLT_THUNDER, 5f, 0.5f);
        for (Player p : playersNear(center, 160)) {
            plugin.packetFx().shake(p, 1f, climaxTicks);
            plugin.packetFx().tint(p, TextColor.color(0xFFFFFF), 3, 0, 5, 25);
            plugin.packetFx().fov(p, 1.3f);
        }
    }

    private void climax() {
        double t = Math.min(1, phaseAge / (double) climaxTicks);
        double e = Util.easeOut(t);
        drawCircle(1);
        drawRays(1, 1);
        drawColumn(Util.lerp(colR, beamMax, e), skyH * 1.6, 0.05 * Math.sin(phaseAge));
        columnFx(Util.lerp(colR, beamMax, e), 60);
        // hình chóp tia: từ đỉnh trời xuống vòng tròn đáy đang nở
        Location apex = center.clone().add(0, skyH * 1.1, 0);
        double baseR = beamMax * 1.6 * e + 2;
        for (int k = 0; k < pyramid.length; k++) {
            double a = k * Util.TAU / pyramid.length + phaseAge * 0.03;
            Fx.updateBeam(pyramid[k], apex, center.clone().add(Math.cos(a) * baseR, 0, Math.sin(a) * baseR), 0.9f, 1);
        }
        world.spawnParticle(Particle.END_ROD, center.clone().add(0, 2, 0), 30, beamMax * .5, 6, beamMax * .5, 0.3, null, true);
        world.spawnParticle(Particle.EXPLOSION, center.clone().add(0, 1, 0), 4, baseR * .6, 1, baseR * .6, 0, null, true);
        if (phaseAge == 8 || phaseAge == 18) damageArea(center, damageR, damage * 0.35, 2.0, true);
        if (phaseAge % 6 == 0) tintPlayers(3);
        if (phaseAge >= climaxTicks) { phase = Phase.AFTER; phaseAge = 0; webHeights = null; }
    }

    private void after() {
        double t = phaseAge / (double) afterTicks;
        // cột trung tâm tồn tại rồi tan
        double fade = Util.clamp((t - 0.55) / 0.45, 0, 1);
        drawColumn(Util.lerp(beamMax, 0.05, Util.easeIn(fade)), skyH * 1.6 * (1 - fade * 0.7), 0.04 * Math.sin(phaseAge * 0.6));
        Location apex = center.clone().add(0, skyH * 1.1, 0);
        double baseR = beamMax * 1.6 + 2;
        for (int k = 0; k < pyramid.length; k++) {
            double a = k * Util.TAU / pyramid.length + (phaseAge + climaxTicks) * 0.03;
            Location base = center.clone().add(Math.cos(a) * baseR * (1 - fade), 0, Math.sin(a) * baseR * (1 - fade));
            Fx.updateBeam(pyramid[k], apex, base, (float) (0.9 * (1 - fade) + 0.02), 1);
        }
        // tia mặt đất & sao trời mờ dần
        drawRays(1 - fade * 0.3, 1 - fade);
        drawWeb(phaseAge);
        if (phaseAge % 10 == 0) darken(center, 150, 20000 - (long) (t * 8000));
        if (phaseAge % 20 == 0) sound(center, Sound.BLOCK_BEACON_AMBIENT, 3f, 0.5f);
        if (phaseAge == afterTicks - 15) for (Player p : playersNear(center, 160)) { p.resetPlayerTime(); plugin.packetFx().resetFov(p); }
        if (phaseAge >= afterTicks) {
            scope.clear();
            phase = Phase.WAIT; phaseAge = 0;
        }
    }

    /** Lưới tia + vòng đồng tâm bám theo địa hình hố vừa tạo. */
    private void drawWeb(int tick) {
        int rays = 32, samplesPerRay = 22;
        double len = craterR + 10;
        if (webHeights == null || tick % 12 == 0) {
            if (webHeights == null) webHeights = new double[rays][samplesPerRay];
            for (int k = 0; k < rays; k++) {
                double a = k * Util.TAU / rays;
                for (int s = 0; s < samplesPerRay; s++) {
                    double dd = 1 + s * (len / samplesPerRay);
                    int x = (int) Math.floor(center.getX() + Math.cos(a) * dd), z = (int) Math.floor(center.getZ() + Math.sin(a) * dd);
                    webHeights[k][s] = world.isChunkLoaded(x >> 4, z >> 4) ? groundY(x, z) + 1.15 : center.getY();
                }
            }
        }
        if (tick % 2 != 0) return;
        for (int k = 0; k < rays; k++) {
            double a = k * Util.TAU / rays;
            for (int s = 0; s < samplesPerRay; s++) {
                double dd = 1 + s * (len / samplesPerRay);
                Fx.dust(new Location(world, center.getX() + Math.cos(a) * dd, webHeights[k][s], center.getZ() + Math.sin(a) * dd),
                        215, 120, 255, 1.5f, 1, 0.02);
            }
        }
        for (double rr : webRings) {
            int n = (int) Math.min(120, rr * 3.2);
            for (int k = 0; k < n; k++) {
                double a = k * Util.TAU / n + tick * 0.01;
                int x = (int) Math.floor(center.getX() + Math.cos(a) * rr), z = (int) Math.floor(center.getZ() + Math.sin(a) * rr);
                if (!world.isChunkLoaded(x >> 4, z >> 4)) continue;
                Fx.dust(new Location(world, x + .5, groundY(x, z) + 1.15, z + .5), 170, 90, 255, 1.4f, 1, 0.02);
            }
        }
    }
}
