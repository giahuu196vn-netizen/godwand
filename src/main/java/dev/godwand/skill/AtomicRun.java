package dev.godwand.skill;

import dev.godwand.GodWandPlugin;
import dev.godwand.core.Fx;
import dev.godwand.core.RingFx;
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
import org.joml.Quaternionf;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * I am Atomic:
 *  CAST   : vòng ma pháp 3 lớp + hình lục mang + rune, tia sáng lan trên đất và trời, cột sáng tròn dâng,
 *           3 quỹ đạo electron (như nguyên tử) quay quanh cột; trời chuyển tím.
 *  HOLD   : chờ chuột phải để thả (hoặc tự bắn sau hold-max-ticks).
 *  CLIMAX : cột sáng khổng lồ + chóp tia + vòng sóng dâng dọc cột + sét; hố khổng lồ mở rộng; sát thương cực lớn.
 *  AFTER  : lưới tia/vòng đồng tâm bám địa hình, cột tan dần.
 */
public final class AtomicRun extends SkillRun {
    private enum Phase { CAST, HOLD, CLIMAX, AFTER, WAIT }

    private final int castTicks = i("cast-ticks", 90), holdMax = i("hold-max-ticks", 140), climaxTicks = i("climax-ticks", 40);
    private final int afterTicks = i("aftermath-ticks", 140), restoreDelay = i("restore-delay-ticks", 400);
    private final boolean requireRelease = b("require-release", true), freeze = b("freeze-player", true);
    private final double ringR = d("ring-radius", 9.0), rayLen = d("ground-ray-length", 46), skyH = d("sky-height", 90);
    private final int groundRays = i("ground-ray-count", 28), skyRays = i("sky-ray-count", 12);
    private final double colR = d("column-radius", 2.2), beamMax = d("beam-radius-max", 11.0);
    private final double craterR = d("crater-radius", 36), craterDepth = d("crater-depth", 16);
    private final double damage = d("damage", 600), damageR = d("damage-radius", 80);
    private final double orbitR = d("orbit-radius", 14), orbitH = d("orbit-height", 24);
    private final List<Double> webRings = cfg.getDoubleList("web-rings");

    private static final String[] RUNES = {"ᚠ", "ᚦ", "ᚨ", "ᚱ", "ᚲ", "ᚷ", "ᚹ", "ᛇ"};
    private final BlockData purple = Bukkit.createBlockData(Material.PURPLE_CONCRETE);
    private final BlockData magenta = Bukkit.createBlockData(Material.MAGENTA_CONCRETE);
    private final BlockData glass = Bukkit.createBlockData(Material.PURPLE_STAINED_GLASS);
    private final BlockData white = Bukkit.createBlockData(Material.WHITE_CONCRETE);
    private final BlockData cyan = Bukkit.createBlockData(Material.LIGHT_BLUE_CONCRETE);

    private final Location center;
    private final RingFx ringOuter, ringMid, ringInner, ringFar, ringCrown;
    private final TextDisplay iAmText;
    private final org.bukkit.entity.ItemDisplay darkSword;
    private final boolean pull = b("pull-players", true);
    private final double pullR = d("pull-radius", 70);
    private final RingFx[] orbits = new RingFx[3];
    private final BlockDisplay[] electrons = new BlockDisplay[3];
    private final BlockDisplay[] hex = new BlockDisplay[6];
    private final TextDisplay[] runes = new TextDisplay[RUNES.length];
    private final BlockDisplay[] gRays, sRays, pyramid = new BlockDisplay[12];
    private final BlockDisplay[] colGlass = new BlockDisplay[3], colCore = new BlockDisplay[2];
    private final Vector[] skyDirs;
    private Phase phase = Phase.CAST;
    private int phaseAge;
    private boolean released;
    private double[][] webHeights;
    private final List<PotionEffectType> applied = new ArrayList<>();

    public AtomicRun(GodWandPlugin plugin, Player p) {
        super(plugin, p, SkillId.I_AM_ATOMIC);
        center = new Location(world, p.getLocation().getBlockX() + .5, p.getLocation().getBlockY(), p.getLocation().getBlockZ() + .5);
        Location flat = center.clone().add(0, 0.06, 0);
        ringOuter = new RingFx(scope, 32, 0.22f, purple, flat);
        ringMid = new RingFx(scope, 24, 0.16f, magenta, flat);
        ringInner = new RingFx(scope, 16, 0.12f, white, flat);
        ringFar = new RingFx(scope, 40, 0.14f, cyan, flat);
        ringCrown = new RingFx(scope, 28, 0.4f, white, flat);
        darkSword = Fx.item(scope, p.getLocation().add(0, 3, 0), new org.bukkit.inventory.ItemStack(Material.NETHERITE_SWORD), 0.1f, 2);
        iAmText = Fx.billboardText(scope, center.clone().add(0, 4.2, 0), "I AM", TextColor.color(0xF2CCFF), 6f);
        for (int k = 0; k < 6; k++) hex[k] = Fx.beam(scope, flat, flat.clone().add(0.1, 0, 0), 0.12f, k % 2 == 0 ? magenta : purple);
        gRays = new BlockDisplay[groundRays];
        sRays = new BlockDisplay[skyRays];
        skyDirs = new Vector[skyRays];
        for (int k = 0; k < skyRays; k++) {
            double az = k * Util.TAU / skyRays + Util.rnd() * 0.3, el = Math.toRadians(Util.rnd(20, 75));
            skyDirs[k] = new Vector(Math.cos(az) * Math.cos(el), Math.sin(el), Math.sin(az) * Math.cos(el));
            sRays[k] = Fx.beam(scope, flat, flat.clone().add(0.1, 0.1, 0), 0.28f, k % 2 == 0 ? magenta : white);
        }
        for (int k = 0; k < groundRays; k++) gRays[k] = Fx.beam(scope, flat, flat.clone().add(0.1, 0, 0.1), 0.2f, k % 2 == 0 ? purple : magenta);
        for (int k = 0; k < runes.length; k++) runes[k] = Fx.flatText(scope, flat, RUNES[k], TextColor.color(0xE6A8FF), 4f, 0);
        for (int k = 0; k < 3; k++) {
            colGlass[k] = Fx.bright(Fx.block(scope, center, glass, 0.1f, 0.1f, 0.1f, new Quaternionf(), 1));
            orbits[k] = new RingFx(scope, 24, 0.12f, k == 1 ? cyan : magenta, flat);
            electrons[k] = Fx.bright(Fx.block(scope, center, white, 0.1f, 0.1f, 0.1f, new Quaternionf(), 1));
        }
        for (int k = 0; k < 2; k++) colCore[k] = Fx.bright(Fx.block(scope, center, white, 0.1f, 0.1f, 0.1f, new Quaternionf(), 1));

        if (freeze) {
            int dur = castTicks + holdMax + 40;
            p.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, dur, 7, false, false, false));
            p.addPotionEffect(new PotionEffect(PotionEffectType.JUMP_BOOST, dur, 200, false, false, false));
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
        unbury(player);
        switch (phase) {
            case CAST -> cast();
            case HOLD -> hold();
            case CLIMAX -> climax();
            case AFTER -> after();
            case WAIT -> { return phaseAge >= restoreWait(restoreDelay); }
        }
        return false;
    }

    @Override
    protected void onEnd(boolean cancelled) {
        for (PotionEffectType t : applied) player.removePotionEffect(t);
        finishTerrain(bl -> { if (Util.rnd() < 0.04) world.spawnParticle(Particle.END_ROD, bl.getLocation().add(.5, 1, .5), 1, .2, .3, .2, 0.01, null, true); });
        for (Player p : playersNear(center, 200)) { p.resetPlayerTime(); plugin.packetFx().resetFov(p); }
    }

    // ---------------- hiển thị dùng chung ----------------
    private void drawCircle(double p) {
        double grow = Util.easeOut(Math.min(1, p * 2.5));
        double rotA = age * 0.05;
        Location flat = center.clone().add(0, 0.06, 0);
        ringOuter.update(flat, ringR * grow, rotA, 0, 0, 0.22f, 1);
        ringMid.update(flat, ringR * 0.72 * grow, -rotA * 1.4, 0, 0, 0.16f, 1);
        ringInner.update(flat, ringR * 0.4 * grow, rotA * 2, 0, 0, 0.12f, 1);
        ringFar.update(flat, ringR * 1.55 * grow, -rotA * 0.6, 0, 0, 0.14f, 1);
        if (age % 3 == 0) for (int k = 0; k < 72; k++) {
            double a = k * Util.TAU / 72 - rotA * 0.6;
            double r0 = ringR * 1.55 * grow, r1 = r0 + (k % 6 == 0 ? 1.6 : 0.7);
            for (double rr = r0; rr <= r1; rr += 0.35)
                Fx.dustT(center.clone().add(Math.cos(a) * rr, 0.12, Math.sin(a) * rr), Color.fromRGB(170, 240, 255), Color.fromRGB(150, 90, 255), 1.1f, 1, 0.01);
        }
        // hình lục mang (2 tam giác ngược chiều)
        double hr = ringR * 0.7 * grow;
        for (int t = 0; t < 2; t++) {
            double base = (t == 0 ? Math.PI / 2 : -Math.PI / 2) + rotA * (t == 0 ? 1 : -1) * 0.6;
            for (int k = 0; k < 3; k++) {
                double a0 = base + k * Util.TAU / 3, a1 = base + (k + 1) * Util.TAU / 3;
                Location p0 = flat.clone().add(Math.cos(a0) * hr, 0.02, Math.sin(a0) * hr);
                Location p1 = flat.clone().add(Math.cos(a1) * hr, 0.02, Math.sin(a1) * hr);
                Fx.updateBeam(hex[t * 3 + k], p0, p1, 0.12f, 1);
            }
        }
        for (int k = 0; k < runes.length; k++) {
            double a = -rotA * 1.3 + k * Util.TAU / runes.length;
            Location l = center.clone().add(Math.cos(a) * ringR * 0.86 * grow, 0.07, Math.sin(a) * ringR * 0.86 * grow);
            Fx.rotateFlatText(runes[k], l, (float) (4f * Math.max(0.1, grow)), (float) (-a + Math.PI / 2));
        }
        if (age % 2 == 0) for (int k = 0; k < 48; k++) {
            double a = k * Util.TAU / 48 + rotA;
            Fx.dustT(center.clone().add(Math.cos(a) * ringR * grow, 0.15, Math.sin(a) * ringR * grow), Color.fromRGB(230, 140, 255), Color.fromRGB(110, 40, 255), 1.3f, 1, 0.02);
        }
    }

    /** 3 quỹ đạo electron nghiêng, mỗi quỹ đạo 1 hạt sáng chạy quanh. */
    private void drawOrbits(double p) {
        if (age % 2 != 0) return;
        double g = Util.easeOut(Math.min(1, p));
        Location oc = center.clone().add(0, orbitH * g, 0);
        for (int k = 0; k < 3; k++) {
            double yaw = k * Math.PI / 3 + age * 0.02, tilt = 1.15;
            orbits[k].update(oc, orbitR * g, 0, tilt, yaw, 0.12f, 2);
            Location e = RingFx.point(oc, orbitR * g, age * 0.17 + k * 2.1, tilt, yaw);
            Fx.box(electrons[k], e, (float) (0.9 * g + 0.05), (float) (0.9 * g + 0.05), (float) (0.9 * g + 0.05), 2);
            Fx.dustT(e, Color.WHITE, Color.fromRGB(200, 120, 255), 2.0f, 3, 0.2);
        }
        Fx.dustT(oc, Color.WHITE, Color.fromRGB(255, 120, 255), 2.6f, 4, 0.4);   // hạt nhân
    }

    private void drawColumn(double radius, double height, double pulse) {
        double r = radius * (1 + pulse);
        Location mid = center.clone().add(0, height / 2, 0);
        float spin = age * 0.04f;
        for (int k = 0; k < 3; k++) Fx.boxYaw(colGlass[k], mid, (float) r, (float) height, (float) r, spin + k * (float) (Math.PI / 6), 2);
        for (int k = 0; k < 2; k++) Fx.boxYaw(colCore[k], mid, (float) (r * 0.42), (float) height, (float) (r * 0.42), -spin * 2 + k * (float) (Math.PI / 4), 2);
    }

    private void drawRays(double groundP, double skyP) {
        Location o = center.clone().add(0, 0.12, 0);
        for (int k = 0; k < gRays.length; k++) {
            double a = k * Util.TAU / gRays.length + age * 0.004;
            Fx.updateBeam(gRays[k], o, o.clone().add(Math.cos(a) * rayLen * groundP, 0, Math.sin(a) * rayLen * groundP), 0.2f, 1);
        }
        Location so = center.clone().add(0, 1, 0);
        for (int k = 0; k < sRays.length; k++)
            Fx.updateBeam(sRays[k], so, so.clone().add(skyDirs[k].clone().multiply(skyH * 0.75 * skyP)), 0.28f, 1);
        if (age % 3 == 0) for (int k = 0; k < gRays.length; k += 2) {
            double a = k * Util.TAU / gRays.length;
            for (double dd = 2; dd < rayLen * groundP; dd += 2.5) {
                int x = (int) Math.floor(center.getX() + Math.cos(a) * dd), z = (int) Math.floor(center.getZ() + Math.sin(a) * dd);
                if (!world.isChunkLoaded(x >> 4, z >> 4)) continue;
                Fx.dustT(new Location(world, x + .5, groundY(x, z) + 1.1, z + .5), Color.fromRGB(230, 130, 255), Color.fromRGB(120, 60, 255), 1.4f, 1, 0.02);
            }
        }
    }

    private void columnFx(double radius, double height) {
        for (int s = 0; s < 3; s++) for (int k = 0; k < 14; k++) {
            double u = k / 14.0, a = age * 0.25 + s * Util.TAU / 3 + u * 5;
            double y = ((age * 1.4 + u * height) % Math.max(1, height));
            Fx.dustT(center.clone().add(Math.cos(a) * (radius + 1.2), y, Math.sin(a) * (radius + 1.2)),
                    Color.fromRGB(255, 170, 255), Color.fromRGB(120, 40, 255), 1.5f, 1, 0.02);
        }
        if (age % 4 == 0) {
            double a = Util.rnd() * Util.TAU, r = Util.rnd(4, ringR * 1.5);
            Fx.bolt(center.clone().add(0, Util.rnd(8, 30), 0), center.clone().add(Math.cos(a) * r, 0.2, Math.sin(a) * r),
                    8, 2.0, Color.fromRGB(230, 150, 255), Color.WHITE);
        }
    }

    /** Thanh kiếm tối màu giơ cao trên đầu người chơi, phát sáng tím. */
    private void drawSword(double grow, double glow) {
        if (darkSword == null) return;
        Fx.aimItem(darkSword, player.getLocation().add(0, 3.4 + Math.sin(age * 0.08) * 0.15, 0), new Vector(0, 1, 0), (float) (3.2 * grow + 0.1), 2);
        if (age % 2 == 0) Fx.dustT(player.getLocation().add(0, 4.2, 0), Color.WHITE, Color.fromRGB(190, 90, 255), (float) (1.5 + glow), 3, 0.6);
    }

    /** Xoắn ốc hạt quanh cột + chữ I AM bay lên theo tiến độ. */
    private void helix(double height) {
        for (int s = 0; s < 2; s++) for (int k = 0; k < 10; k++) {
            double u = (k / 10.0 + age * 0.02) % 1.0, a = u * Util.TAU * 6 + s * Math.PI;
            double r = colR + 2.2 + Math.sin(u * 9 + age * 0.1) * 0.5;
            world.spawnParticle(Particle.END_ROD, center.clone().add(Math.cos(a) * r, u * height, Math.sin(a) * r), 1, 0, 0, 0, 0, null, true);
        }
    }

    /** Người chơi khác bị hút nhẹ vào tâm, phát sáng, bị sét nhắm vào. Chạy ở CAST/HOLD. */
    private void affectOthers(double p) {
        if (!pull || !hitPlayers()) return;
        for (Player o : others(center, pullR)) {
            if (age % 2 == 0) {
                Vector v = center.toVector().subtract(o.getLocation().toVector());
                double dist = v.length();
                if (dist > 4) {
                    v.setY(0).normalize().multiply(0.05 + 0.14 * p);
                    o.setVelocity(o.getVelocity().add(v));
                }
            }
            if (age % 20 == 0) {
                o.addPotionEffect(new PotionEffect(PotionEffectType.GLOWING, 60, 0, false, false, false));
                o.addPotionEffect(new PotionEffect(PotionEffectType.DARKNESS, 80, 0, false, false, false));
                o.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 40, 1, false, false, false));
            }
            if (age % 14 == 0 && p > 0.3) {
                Location top = o.getLocation().add(Util.rnd(-3, 3), 25, Util.rnd(-3, 3));
                Fx.bolt(top, o.getLocation().add(0, 1, 0), 9, 2.2, Color.fromRGB(230, 150, 255), Color.WHITE);
                sound(o.getLocation(), Sound.ENTITY_LIGHTNING_BOLT_IMPACT, 1.2f, 1.6f);
            }
        }
    }

    private void tintPlayers(int level) {
        for (Player p : playersNear(center, 160)) plugin.packetFx().tint(p, TextColor.color(0xA030FF), level, 2, 6, 6);
    }

    // ---------------- các pha ----------------
    private void cast() {
        double p = Math.min(1, age / (double) castTicks);
        drawCircle(p);
        drawOrbits(p);
        drawRays(Util.easeOut(p), Util.easeOut(Math.max(0, p - 0.25) / 0.75));
        double h = skyH * Util.easeOut(Math.max(0, p - 0.2) / 0.8);
        drawColumn(colR * Util.easeOut(p), h + 0.1, 0);
        columnFx(colR, Math.max(3, h));
        helix(Math.max(3, h * 0.6));
        drawSword(Util.easeOut(p), 0.5);
        affectOthers(p);
        if (iAmText != null && iAmText.isValid()) iAmText.teleport(center.clone().add(0, 4.2 + p * 3, 0));
        if (age > 20 && age % 10 == 0) darken(center, 160, 14000 + (long) (p * 6000));
        if (age % 6 == 0) tintPlayers(p > 0.7 ? 2 : p > 0.35 ? 1 : 0);
        if (age % 10 == 0) { sound(center, Sound.BLOCK_BEACON_POWER_SELECT, 3f, (float) (0.5 + p)); plugin.wand().setCharge(player, (int) (p * 100)); }
        if (age == castTicks / 2 && iAmText != null && iAmText.isValid()) iAmText.text(Component.text("ATOMIC", TextColor.color(0xE08CFF)).decorate(net.kyori.adventure.text.format.TextDecoration.BOLD));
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
        drawOrbits(1);
        drawRays(1, 1);
        drawColumn(colR, skyH, pulse);
        columnFx(colR, Math.min(skyH, 50));
        helix(40);
        drawSword(1, 1);
        affectOthers(1);
        if (phaseAge % 20 == 5) wave(center, ringR * 1.8, 16, 0.25f, Material.PURPLE_CONCRETE);
        if (phaseAge % 10 == 0) darken(center, 160, 20000);
        if (phaseAge % 5 == 0) shake(center, 60, 0.5f, 4);
        if (phaseAge % 12 == 0) sound(center, Sound.BLOCK_BEACON_AMBIENT, 3f, 0.6f);
        if (released || phaseAge >= holdMax) ignite();
    }

    private void ignite() {
        phase = Phase.CLIMAX;
        phaseAge = 0;
        for (int k = 0; k < pyramid.length; k++)
            pyramid[k] = Fx.bright(Fx.beam(scope, center, center.clone().add(0, 1, 0), 0.8f, k % 2 == 0 ? white : magenta));
        Location bowl = center.clone().add(0, craterR * 0.5 - craterDepth, 0);
        List<Block> blocks = sphereSolid(bowl, craterR, craterDepth / craterR);
        blocks.removeIf(b -> b.getY() < center.getBlockY() - craterDepth);
        terrain.carve(blocks, rem -> {
            if (Util.rnd() < 0.05) swarm.debris(rem.block().getLocation().add(.5, .5, .5), rem.data(),
                    debrisVelocity(center, rem.block().getLocation(), 1.8, 1.8), 50);
        });
        damageArea(center, damageR, damage, 4.0, true);
        wave(center, 70, 40, 1.0f, Material.WHITE_CONCRETE);
        wave(center, 52, 34, 0.7f, Material.MAGENTA_CONCRETE);
        wave(center, 36, 28, 0.5f, Material.PURPLE_CONCRETE);
        for (int k = 0; k < 8; k++) {
            double a = k * Util.TAU / 8;
            world.strikeLightningEffect(center.clone().add(Math.cos(a) * 16, 0, Math.sin(a) * 16));
        }
        sound(center, Sound.ENTITY_GENERIC_EXPLODE, 5f, 0.5f);
        sound(center, Sound.ENTITY_WARDEN_SONIC_BOOM, 5f, 0.5f);
        sound(center, Sound.ENTITY_LIGHTNING_BOLT_THUNDER, 5f, 0.5f);
        if (iAmText != null) scope.remove(iAmText);
        if (hitPlayers()) for (Player o : others(center, damageR)) {
            o.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, 80, 0, false, false, false));
            o.addPotionEffect(new PotionEffect(PotionEffectType.NAUSEA, 120, 0, false, false, false));
            o.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 60, 3, false, false, false));
            o.sendMessage(Component.text(player.getName() + " đã giải phóng I AM ATOMIC!", NamedTextColor.LIGHT_PURPLE));
        }
        for (Player p : playersNear(center, 180)) {
            plugin.packetFx().shake(p, 1f, climaxTicks);
            plugin.packetFx().tint(p, TextColor.color(0xFFFFFF), 3, 0, 5, 25);
            plugin.packetFx().fov(p, 1.3f);
        }
    }

    private void climax() {
        double t = Math.min(1, phaseAge / (double) climaxTicks);
        double e = Util.easeOut(t);
        drawCircle(1);
        drawOrbits(1);
        drawRays(1, 1);
        drawColumn(Util.lerp(colR, beamMax, e), skyH * 1.6, 0.05 * Math.sin(phaseAge));
        columnFx(Util.lerp(colR, beamMax, e), 60);
        Location apex = center.clone().add(0, skyH * 1.1, 0);
        double baseR = beamMax * 1.8 * e + 2;
        for (int k = 0; k < pyramid.length; k++) {
            double a = k * Util.TAU / pyramid.length + phaseAge * 0.03;
            Fx.updateBeam(pyramid[k], apex, center.clone().add(Math.cos(a) * baseR, 0, Math.sin(a) * baseR), 0.9f, 1);
        }
        ringCrown.update(center.clone().add(0, skyH * 0.9, 0), Util.lerp(colR, beamMax * 1.6, e), phaseAge * 0.2, 0.25, phaseAge * 0.05, 0.4f, 1);
        helix(60);
        drawSword(1, 2);
        if (phaseAge % 5 == 0) for (Player o : others(center, damageR)) Fx.bolt(center.clone().add(0, 30, 0), o.getLocation().add(0, 1, 0), 10, 3.0, Color.fromRGB(230, 150, 255), Color.WHITE);
        if (phaseAge % 4 == 1 && phaseAge < 30) wave(center.clone().add(0, phaseAge * 1.2, 0), 9 + beamMax * e, 14, 0.35f, phaseAge % 8 == 1 ? Material.WHITE_CONCRETE : Material.MAGENTA_CONCRETE);
        world.spawnParticle(Particle.END_ROD, center.clone().add(0, 2, 0), 30, beamMax * .5, 6, beamMax * .5, 0.3, null, true);
        world.spawnParticle(Particle.EXPLOSION, center.clone().add(0, 1, 0), 4, baseR * .6, 1, baseR * .6, 0, null, true);
        if (phaseAge == 8 || phaseAge == 18) damageArea(center, damageR, damage * 0.35, 2.0, true);
        if (phaseAge % 6 == 0) tintPlayers(3);
        if (phaseAge >= climaxTicks) { phase = Phase.AFTER; phaseAge = 0; webHeights = null; }
    }

    private void after() {
        double t = phaseAge / (double) afterTicks;
        double fade = Util.clamp((t - 0.55) / 0.45, 0, 1);
        drawColumn(Util.lerp(beamMax, 0.05, Util.easeIn(fade)), skyH * 1.6 * (1 - fade * 0.7), 0.04 * Math.sin(phaseAge * 0.6));
        Location apex = center.clone().add(0, skyH * 1.1, 0);
        double baseR = beamMax * 1.8 + 2;
        for (int k = 0; k < pyramid.length; k++) {
            double a = k * Util.TAU / pyramid.length + (phaseAge + climaxTicks) * 0.03;
            Location base = center.clone().add(Math.cos(a) * baseR * (1 - fade), 0, Math.sin(a) * baseR * (1 - fade));
            Fx.updateBeam(pyramid[k], apex, base, (float) (0.9 * (1 - fade) + 0.02), 1);
        }
        drawOrbits(1 - fade);
        drawSword(1 - fade, 1);
        ringCrown.update(center.clone().add(0, skyH * 0.9, 0), Math.max(0.1, beamMax * 1.6 * (1 - fade)), phaseAge * 0.2, 0.25, phaseAge * 0.05, (float) (0.4 * (1 - fade) + 0.02), 1);
        drawCircle(1 - fade * 0.5);
        drawRays(1 - fade * 0.3, 1 - fade);
        drawWeb(phaseAge);
        columnFx(Math.max(0.2, beamMax * (1 - fade)), 50);
        if (phaseAge % 10 == 0) darken(center, 160, 20000 - (long) (t * 8000));
        if (phaseAge % 20 == 0) sound(center, Sound.BLOCK_BEACON_AMBIENT, 3f, 0.5f);
        if (phaseAge == afterTicks - 15) for (Player p : playersNear(center, 180)) { p.resetPlayerTime(); plugin.packetFx().resetFov(p); }
        if (phaseAge >= afterTicks) { scope.clear(); phase = Phase.WAIT; phaseAge = 0; }
    }

    /** Lưới tia + vòng đồng tâm bám địa hình hố vừa tạo. */
    private void drawWeb(int tick) {
        int rays = 32, samplesPerRay = 24;
        double len = craterR + 12;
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
                Fx.dustT(new Location(world, center.getX() + Math.cos(a) * dd, webHeights[k][s], center.getZ() + Math.sin(a) * dd),
                        Color.fromRGB(235, 140, 255), Color.fromRGB(120, 60, 255), 1.5f, 1, 0.02);
            }
        }
        for (double rr : webRings) {
            int n = (int) Math.min(140, rr * 3.2);
            for (int k = 0; k < n; k++) {
                double a = k * Util.TAU / n + tick * 0.01;
                int x = (int) Math.floor(center.getX() + Math.cos(a) * rr), z = (int) Math.floor(center.getZ() + Math.sin(a) * rr);
                if (!world.isChunkLoaded(x >> 4, z >> 4)) continue;
                Fx.dustT(new Location(world, x + .5, groundY(x, z) + 1.15, z + .5), Color.fromRGB(200, 110, 255), Color.fromRGB(90, 40, 255), 1.4f, 1, 0.02);
            }
        }
    }
}
