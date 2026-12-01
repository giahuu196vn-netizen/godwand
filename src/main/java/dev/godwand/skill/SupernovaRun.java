package dev.godwand.skill;

import dev.godwand.GodWandPlugin;
import dev.godwand.core.Fx;
import dev.godwand.core.Util;
import dev.godwand.wand.SkillId;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;

import java.util.List;

/**
 * Supernova: tích tụ ~7s (cấu hình) -> hố đen viền hồng/tím hút khối & sinh vật thành dòng xoáy ->
 * (hết sạc hoặc chuột phải lần 2) nổ: sóng xung kích, hố lớn mở rộng từ tâm ra ngoài, sát thương diện rộng.
 */
public final class SupernovaRun extends SkillRun {
    private enum Phase { CHARGE, BLAST, WAIT }

    private final int chargeTicks = i("charge-ticks", 140), perTick = i("blocks-per-tick", 10), maxFly = i("max-flying", 260);
    private final double minRelease = d("min-release-fraction", 0.35), castDist = d("cast-distance", 16), height = d("height", 16);
    private final double coreSize = d("core-size", 5.0), pullR = d("pull-radius", 40), craterR = d("crater-radius", 26);
    private final double damage = d("damage", 60), damageR = d("damage-radius", 45), knock = d("knockback", 3.0);
    private final boolean darkenSky = b("sky-darken", true);
    private final int restoreDelay = i("restore-delay-ticks", 300);
    private static final TextColor PINK = TextColor.color(0xFF4FB8);

    private final Location core, impact;
    private final Vortex vortex;
    private final BlockDisplay[] cubes = new BlockDisplay[3];
    private Phase phase = Phase.CHARGE;
    private int phaseAge;
    private int releaseAge = -1;
    private float spinA;
    private double chargeFrac;

    public SupernovaRun(GodWandPlugin plugin, Player p) {
        super(plugin, p, SkillId.SUPERNOVA);
        Vector fwd = p.getLocation().getDirection().setY(0);
        if (fwd.lengthSquared() < 1e-4) fwd = new Vector(0, 0, 1);
        fwd.normalize();
        Location base = p.getLocation().add(fwd.multiply(castDist));
        int gy = groundY(base.getBlockX(), base.getBlockZ());
        impact = new Location(world, base.getX(), gy + 1, base.getZ());
        core = impact.clone().add(0, height, 0);
        vortex = new Vortex(world, swarm, terrain, core, pullR, maxFly);
        vortex.inward = 0.55; vortex.spin = 0.3; vortex.consumeR = coreSize * 0.45;
        for (int k = 0; k < 3; k++)
            cubes[k] = Fx.block(scope, core, Bukkit.createBlockData(Material.BLACK_CONCRETE), 0.3f, 0.3f, 0.3f, new Quaternionf(), 1);
        sound(core, Sound.ENTITY_WITHER_SPAWN, 2f, 0.5f);
    }

    @Override public boolean acceptsInput() { return phase == Phase.CHARGE; }

    @Override
    public void onUse() {
        if (phase == Phase.CHARGE && chargeFrac >= minRelease) releaseAge = age;
        else player.sendActionBar(net.kyori.adventure.text.Component.text("Chưa đủ năng lượng...", net.kyori.adventure.text.format.NamedTextColor.GRAY));
    }

    @Override
    protected boolean onTick() {
        phaseAge++;
        return switch (phase) {
            case CHARGE -> { charge(); yield false; }
            case BLAST -> { blast(); yield false; }
            case WAIT -> phaseAge >= restoreWait(restoreDelay);
        };
    }

    @Override
    protected void onEnd(boolean cancelled) {
        finishTerrain(bl -> {
            if (Util.rnd() < 0.05) world.spawnParticle(Particle.END_ROD, bl.getLocation().add(.5, 1, .5), 1, .2, .3, .2, 0.01, null, true);
        });
        for (Player p : playersNear(core, 120)) plugin.packetFx().resetFov(p);
    }

    private void charge() {
        chargeFrac = Math.min(1, age / (double) chargeTicks);
        double s = Util.lerp(0.5, coreSize, Math.pow(chargeFrac, 1.5));
        drawHole(s, 1.0);
        vortex.harvest((int) Math.max(1, perTick * (0.4 + chargeFrac)));
        vortex.tick();
        pullEntities(chargeFrac);

        if (darkenSky && chargeFrac > 0.15 && age % 20 == 0) darken(core, 140, 16000 + (long) (chargeFrac * 2000));
        int beat = (int) Util.lerp(14, 3, chargeFrac);
        if (age % beat == 0) sound(core, Sound.ENTITY_WARDEN_HEARTBEAT, 2.2f, (float) (0.6 + chargeFrac * 0.8));
        if (age % 20 == 0) sound(core, Sound.BLOCK_PORTAL_AMBIENT, 2f, (float) (0.5 + chargeFrac * 0.5));
        if (age % 5 == 0) {
            for (Player p : playersNear(core, 100)) {
                plugin.packetFx().shake(p, (float) (0.15 + chargeFrac * 0.5), 4);
            }
        }
        if (age % 10 == 0) plugin.wand().setCharge(player, (int) (chargeFrac * 100));
        if (age % 2 == 0 && chargeFrac > 0.2) {
            int n = 1 + (int) (chargeFrac * 3);
            for (int k = 0; k < n; k++) {
                double a = Util.rnd() * Util.TAU, r = Util.rnd(6, 16 + chargeFrac * 14);
                Location g = impact.clone().add(Math.cos(a) * r, 0.2, Math.sin(a) * r);
                g.setY(groundY(g.getBlockX(), g.getBlockZ()) + 1.2);
                Fx.bolt(core, g, 9, 2.2, Color.fromRGB(255, 90, 200), Color.WHITE);
            }
        }
        if (age % 3 == 0) {
            for (int k = 0; k < 8; k++) {
                double a = k * Util.TAU / 8 + age * 0.01;
                for (double dd = 2; dd < 6 + chargeFrac * 26; dd += 2) {
                    int x = (int) Math.floor(impact.getX() + Math.cos(a) * dd), z = (int) Math.floor(impact.getZ() + Math.sin(a) * dd);
                    if (!world.isChunkLoaded(x >> 4, z >> 4)) continue;
                    Fx.dustT(new Location(world, x + .5, groundY(x, z) + 1.1, z + .5), Color.fromRGB(255, 80, 190), Color.fromRGB(90, 20, 120), 1.2f, 1, 0.04);
                }
            }
        }
        player.sendActionBar(net.kyori.adventure.text.Component.text("Supernova " + (int) (chargeFrac * 100) + "%", PINK));
        if (age >= chargeTicks || releaseAge == age) detonate();
    }

    /** Lõi đen + vòng viền hồng + đĩa bồi tụ. */
    private void drawHole(double s, double glow) {
        spinA += 0.18f;
        for (int k = 0; k < 3; k++) {
            if (cubes[k] == null || !cubes[k].isValid()) continue;
            float sc = (float) (s * (1 - k * 0.18));
            Quaternionf q = new Quaternionf().rotateXYZ(spinA * (k + 1), spinA * .6f * (k + 2), spinA * .35f * (k + 1));
            cubes[k].teleport(core);
            Fx.animate(cubes[k], Fx.centered(new org.joml.Vector3f(sc, sc, sc), q), 1);
        }
        Vector toPlayer = player.getLocation().toVector().subtract(core.toVector()).setY(0);
        if (toPlayer.lengthSquared() < 1e-4) toPlayer = new Vector(1, 0, 0);
        toPlayer.normalize();
        Vector side = toPlayer.clone().crossProduct(new Vector(0, 1, 0)).normalize();
        Vector up = new Vector(0, 1, 0);
        int n = (int) (30 + 50 * glow);
        for (int k = 0; k < n; k++) {
            double a = k * Util.TAU / n + age * 0.05;
            double r = s * 0.78;
            Location l = core.clone().add(side.clone().multiply(Math.cos(a) * r)).add(up.clone().multiply(Math.sin(a) * r)).add(toPlayer.clone().multiply(s * 0.35));
            Fx.dust(l, 255, 70, 200, 1.6f, 1, 0.03);
            if (k % 6 == 0) world.spawnParticle(Particle.ELECTRIC_SPARK, l, 1, .1, .1, .1, 0.05, null, true);
        }
        // đĩa bồi tụ nghiêng
        Vector nrm = new Vector(0.15, 1, 0.1).normalize();
        Vector u = nrm.clone().crossProduct(new Vector(1, 0, 0)).normalize();
        Vector v = nrm.clone().crossProduct(u).normalize();
        for (int k = 0; k < 40; k++) {
            double a = age * 0.4 + k * Util.TAU / 40;
            double r = s * (1.0 + (k % 7) * 0.45);
            Location l = core.clone().add(u.clone().multiply(Math.cos(a) * r)).add(v.clone().multiply(Math.sin(a) * r));
            if (k % 3 == 0) Fx.dust(l, 255, 150, 230, 1.2f, 1, 0.02); else Fx.dust(l, 160, 60, 255, 1.2f, 1, 0.02);
        }
    }

    private void pullEntities(double frac) {
        boolean hitPlayers = plugin.settings().affectPlayers();
        for (var e : world.getNearbyEntities(core, pullR, pullR, pullR)) {
            if (!(e instanceof org.bukkit.entity.LivingEntity le) || e.equals(player) || e instanceof org.bukkit.entity.ArmorStand) continue;
            if (e instanceof Player && !hitPlayers) continue;
            Vector to = core.toVector().subtract(le.getLocation().toVector());
            double dist = to.length();
            if (dist < 0.5) continue;
            le.setVelocity(le.getVelocity().multiply(0.88).add(to.normalize().multiply(0.05 + 0.2 * frac * (1.2 - dist / pullR))));
        }
    }

    private void detonate() {
        phase = Phase.BLAST;
        phaseAge = 0;
        double power = Math.max(0.5, chargeFrac);
        List<Block> blocks = sphereSolid(impact.clone().add(0, craterR * 0.15, 0), craterR * (0.55 + 0.45 * power), 1.0);
        terrain.carve(blocks, rem -> {
            if (Util.rnd() < 0.08) swarm.debris(rem.block().getLocation().add(.5, .5, .5), rem.data(),
                    debrisVelocity(impact, rem.block().getLocation(), 1.4, 1.3), 40);
        });
        vortex.explodePieces(1.8);
        damageArea(impact, damageR, damage * power, knock, true);
        sound(core, Sound.ENTITY_GENERIC_EXPLODE, 4f, 0.5f);
        sound(core, Sound.ENTITY_LIGHTNING_BOLT_THUNDER, 4f, 0.5f);
        sound(core, Sound.ENTITY_WARDEN_SONIC_BOOM, 4f, 0.5f);
        for (Player p : playersNear(core, 100)) {
            plugin.packetFx().shake(p, 1f, 30);
            plugin.packetFx().tint(p, TextColor.color(0xFFFFFF), 3, 0, 4, 20);
            plugin.packetFx().fov(p, 1.25f);
        }
        for (int k = 0; k < 3; k++) if (cubes[k] != null) { scope.remove(cubes[k]); cubes[k] = null; }
        world.spawnParticle(Particle.EXPLOSION_EMITTER, core, 6, 3, 3, 3, 0, null, true);
        wave(impact, craterR * 2.0, 34, 0.9f, Material.MAGENTA_CONCRETE);
        wave(impact, craterR * 1.6, 28, 0.6f, Material.WHITE_CONCRETE);
        wave(impact, craterR * 1.2, 22, 0.4f, Material.PURPLE_CONCRETE);
        world.strikeLightningEffect(impact);
    }

    private void blast() {
        double t = Math.min(1, phaseAge / 36.0);
        double R = craterR * 1.5 * Util.easeOut(t);
        // vỏ cầu + vòng sóng xung kích dưới đất
        int pts = 140;
        List<Vector> sph = Util.sphere(pts);
        for (int k = 0; k < pts; k++) {
            Vector v = sph.get(k);
            Location l = core.clone().add(v.getX() * R * 0.8, v.getY() * R * 0.8, v.getZ() * R * 0.8);
            if (k % 2 == 0) Fx.dust(l, 255, 90, 210, 2.4f, 1, 0.1); else Fx.dust(l, 255, 255, 255, 2.0f, 1, 0.1);
        }
        for (int k = 0; k < 120; k++) {
            double a = k * Util.TAU / 120;
            Location l = impact.clone().add(Math.cos(a) * R, 0.6, Math.sin(a) * R);
            world.spawnParticle(Particle.EXPLOSION, l, 1, 0.3, 0.3, 0.3, 0, null, true);
            if (k % 4 == 0) world.spawnParticle(Particle.CLOUD, l, 1, 0.4, 0.8, 0.4, 0.05, null, true);
        }
        if (phaseAge == 10) damageArea(impact, damageR, damage * 0.4, knock * 0.6, true);
        if (phaseAge == 6) for (Player p : playersNear(core, 140)) p.resetPlayerTime();
        if (phaseAge >= 40) {
            for (Player p : playersNear(core, 120)) plugin.packetFx().resetFov(p);
            phase = Phase.WAIT;
            phaseAge = 0;
        }
    }
}
