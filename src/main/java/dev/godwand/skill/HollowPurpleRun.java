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
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Hollow Purple (video 5597): quả cầu đỏ (chuột phải - đẩy văng) và xanh (chuột trái - hút). Dùng riêng từng quả,
 * hoặc bấm cả hai liên tiếp (combo) để hợp nhất thành cầu tím "RELEASED!" xoá sạch đường bay.
 */
public final class HollowPurpleRun extends SkillRun {
    private enum Phase { IDLE, MERGE, FIRE, BOOM, WAIT }

    private static final class Shot { EnergyOrb orb; Location pos; Vector dir; boolean red; int age; }

    private final int readyMax = i("ready-max-ticks", 600), comboTicks = i("combo-ticks", 30), mergeTicks = i("merge-ticks", 25);
    private final double radius = d("radius", 9), speed = d("speed", 1.8), range = d("range", 150), sep = d("orb-separation", 5);
    private final double shotSpeed = d("shot-speed", 2.4), shotRange = d("shot-range", 80);
    private final double damage = d("damage", 220), redDamage = d("red-damage", 90), blueDamage = d("blue-damage", 60);
    private final int restoreDelay = i("restore-delay-ticks", 200);

    private final EnergyOrb blue, red, purple;
    private final List<Shot> shots = new ArrayList<>();
    private boolean redUsed, blueUsed;
    private int lastRed = -999, lastBlue = -999;
    private Phase phase = Phase.IDLE;
    private int phaseAge;
    private Location pos;
    private Vector dir;
    private double travelled;

    public HollowPurpleRun(GodWandPlugin plugin, Player p) {
        super(plugin, p, SkillId.HOLLOW_PURPLE);
        Location at = anchor();
        blue = new EnergyOrb(scope, Material.LIGHT_BLUE_CONCRETE, Material.BLUE_STAINED_GLASS, at);
        red = new EnergyOrb(scope, Material.RED_CONCRETE, Material.RED_STAINED_GLASS, at);
        purple = new EnergyOrb(scope, Material.PURPLE_CONCRETE, Material.MAGENTA_STAINED_GLASS, at);
        sound(at, Sound.BLOCK_BEACON_ACTIVATE, 3f, 0.6f);
        p.sendActionBar(Component.text("Chuột phải: ĐỎ | Chuột trái: XANH | Cả hai liên tiếp: TÍM", NamedTextColor.LIGHT_PURPLE));
    }

    private Location anchor() { return player.getEyeLocation().add(player.getEyeLocation().getDirection().multiply(5)).add(0, 0.3, 0); }

    private Vector right() {
        double y = Math.toRadians(player.getLocation().getYaw());
        return new Vector(-Math.cos(y), 0, -Math.sin(y));
    }

    @Override public boolean acceptsInput() { return phase == Phase.IDLE; }

    @Override
    public void onUse() {   // chuột phải = ĐỎ
        if (phase != Phase.IDLE || redUsed) return;
        redUsed = true; lastRed = age;
        shoot(true);
    }

    @Override
    public boolean onLeft() {   // chuột trái = XANH
        if (phase != Phase.IDLE) return phase != Phase.WAIT;
        if (blueUsed) return true;
        blueUsed = true; lastBlue = age;
        shoot(false);
        return true;
    }

    private void shoot(boolean isRed) {
        int other = isRed ? lastBlue : lastRed;
        if (Math.abs(age - other) <= comboTicks && (isRed ? blueUsed : redUsed)) { combo(); return; }
        Shot s = new Shot();
        s.red = isRed;
        s.pos = anchor().add(right().multiply(isRed ? sep : -sep));
        s.dir = player.getEyeLocation().getDirection().normalize();
        s.orb = isRed ? new EnergyOrb(scope, Material.RED_CONCRETE, Material.RED_STAINED_GLASS, s.pos)
                : new EnergyOrb(scope, Material.LIGHT_BLUE_CONCRETE, Material.BLUE_STAINED_GLASS, s.pos);
        shots.add(s);
        sound(s.pos, isRed ? Sound.ENTITY_BLAZE_SHOOT : Sound.ENTITY_ILLUSIONER_CAST_SPELL, 3f, 0.7f);
    }

    private void combo() {
        for (Shot s : shots) s.orb.remove();
        shots.clear();
        redUsed = blueUsed = true;
        phase = Phase.MERGE; phaseAge = 0;
        sound(anchor(), Sound.BLOCK_BEACON_POWER_SELECT, 3f, 1.4f);
    }

    @Override protected void onEnd(boolean cancelled) { finishTerrain(bl -> { }); }

    @Override
    protected boolean onTick() {
        phaseAge++;
        switch (phase) {
            case IDLE -> {
                Location a = anchor();
                Vector r = right();
                float size = (float) (2.2 + Math.sin(age * 0.2) * 0.15);
                if (!blueUsed) drawOrb(blue, a.clone().add(r.clone().multiply(-sep)), size, Color.fromRGB(80, 170, 255), Color.WHITE);
                if (!redUsed) drawOrb(red, a.clone().add(r.clone().multiply(sep)), size, Color.fromRGB(255, 60, 60), Color.WHITE);
                if (blueUsed) blue.remove();
                if (redUsed) red.remove();
                moveShots();
                if (age % 12 == 0) sound(a, Sound.BLOCK_AMETHYST_BLOCK_RESONATE, 2f, 0.8f);
                if (age >= readyMax || (redUsed && blueUsed && shots.isEmpty())) { scope.clear(); phase = Phase.WAIT; phaseAge = 0; }
            }
            case MERGE -> {
                double p = Math.min(1, phaseAge / (double) mergeTicks), e = Util.easeIn(p);
                Location a = anchor();
                Vector r = right();
                Location lb = a.clone().add(r.clone().multiply(-sep * (1 - e))), lr = a.clone().add(r.clone().multiply(sep * (1 - e)));
                drawOrb(blue, lb, 2.6f, Color.fromRGB(80, 170, 255), Color.WHITE);
                drawOrb(red, lr, 2.6f, Color.fromRGB(255, 60, 60), Color.WHITE);
                Fx.bolt(lb, lr, 7, 1.2, Color.fromRGB(120, 200, 255), Color.fromRGB(255, 90, 90));
                if (age % 3 == 0) shake(a, 40, (float) (0.2 + p * 0.5), 4);
                if (phaseAge >= mergeTicks) {
                    blue.remove(); red.remove();
                    screenFlash(a, 60, 0xE0B0FF, 3, 3);
                    wave(player.getLocation(), 14, 14, 0.3f, Material.PURPLE_CONCRETE);
                    launch();
                }
            }
            case FIRE -> { fly(); }
            case BOOM -> {
                if (phaseAge == 1) boom();
                if (phaseAge >= 20) { scope.clear(); phase = Phase.WAIT; phaseAge = 0; }
            }
            case WAIT -> { return phaseAge >= restoreWait(restoreDelay); }
        }
        return false;
    }

    private void drawOrb(EnergyOrb o, Location c, float size, Color c1, Color c2) {
        o.update(c, size, age);
        if (age % 2 == 0) for (Vector v : Util.sphere(pc(36))) Fx.dustT(c.clone().add(v.clone().multiply(size * 0.72)), c1, c2, 1.5f, 1, 0.03);
        if (age % 3 == 0) Fx.dustT(c, c2, c1, 2.6f, 3, size * 0.25);
    }

    private void lightning(Location c, double r) {
        if (age % 2 != 0) return;
        for (int k = 0; k < 2; k++) {
            Vector v = Util.sphere(40).get((int) (Util.rnd() * 40)).clone();
            Fx.bolt(c, c.clone().add(v.multiply(r + Util.rnd() * 3)), 6, 1.5, Color.fromRGB(230, 170, 255), Color.WHITE);
        }
    }

    private void moveShots() {
        for (Iterator<Shot> it = shots.iterator(); it.hasNext(); ) {
            Shot s = it.next();
            s.age++;
            s.pos.add(s.dir.clone().multiply(shotSpeed));
            s.orb.update(s.pos, 2.2f, age);
            Fx.dustT(s.pos, s.red ? Color.fromRGB(255, 80, 60) : Color.fromRGB(90, 180, 255), Color.WHITE, 1.8f, pc(5), 0.4);
            boolean hit = s.age * shotSpeed > shotRange || !s.pos.getBlock().isPassable();
            if (!hit) for (Entity e : world.getNearbyEntities(s.pos, 1.6, 1.6, 1.6))
                if (e instanceof LivingEntity && !e.equals(player) && !(e instanceof org.bukkit.entity.ArmorStand) && (!(e instanceof Player) || hitPlayers())) { hit = true; break; }
            if (!hit) continue;
            it.remove();
            s.orb.remove();
            Location c = s.pos.clone();
            if (s.red) {      // đỏ: đẩy văng
                damageArea(c, 12, redDamage, 3.2, true);
                wave(c, 12, 12, 0.35f, Material.RED_CONCRETE);
                world.spawnParticle(Particle.EXPLOSION, c, 4, 2, 2, 2, 0, null, true);
                if (chunksLoaded(c, 4)) terrain.carve(sphereSolid(c, 3.5, 0.9), null);
                sound(c, Sound.ENTITY_GENERIC_EXPLODE, 3f, 0.8f);
            } else {          // xanh: hút
                for (Entity e : world.getNearbyEntities(c, 16, 16, 16))
                    if (e instanceof LivingEntity le && !e.equals(player) && !(e instanceof org.bukkit.entity.ArmorStand) && (!(e instanceof Player) || hitPlayers())) {
                        le.setVelocity(c.toVector().subtract(le.getLocation().toVector()).normalize().multiply(1.4));
                        le.damage(dm(blueDamage), player);
                    }
                wave(c, 16, 14, 0.3f, Material.LIGHT_BLUE_CONCRETE);
                world.spawnParticle(Particle.REVERSE_PORTAL, c, pc(80), 3, 3, 3, 0.4, null, true);
                sound(c, Sound.ENTITY_ENDERMAN_TELEPORT, 3f, 0.5f);
            }
            shake(c, 40, 0.4f, 8);
        }
    }

    private void launch() {
        phase = Phase.FIRE; phaseAge = 0;
        pos = anchor();
        dir = player.getEyeLocation().getDirection().normalize();
        travelled = 0;
        player.showTitle(Title.title(Component.text("RELEASED!", TextColor.color(0xD28CFF)), Component.empty(),
                Title.Times.times(Duration.ofMillis(50), Duration.ofMillis(900), Duration.ofMillis(300))));
        sound(pos, Sound.ENTITY_WARDEN_SONIC_BOOM, 4f, 0.6f);
        sound(pos, Sound.ENTITY_ENDER_DRAGON_GROWL, 4f, 0.5f);
        shake(pos, 80, 0.9f, 20);
    }

    private void fly() {
        pos.add(dir.clone().multiply(speed));
        travelled += speed;
        if (pos.getY() < world.getMinHeight() + 2 || pos.getY() > world.getMaxHeight() - 2 || travelled > range || !chunksLoaded(pos, radius + 2)) {
            phase = Phase.BOOM; phaseAge = 0;
            return;
        }
        drawOrb(purple, pos, (float) (radius * 1.5), Color.fromRGB(190, 90, 255), Color.WHITE);
        lightning(pos, radius);
        var blocks = sphereSolid(pos, radius, 1.0);
        if (!blocks.isEmpty()) {
            Location c = pos.clone();
            terrain.carve(blocks, rem -> {
                if (Util.rnd() < 0.015) swarm.debris(rem.block().getLocation().add(.5, .5, .5), rem.data(),
                        debrisVelocity(c, rem.block().getLocation(), 1.2, 1.2), 30);
            });
        }
        if (phaseAge % 3 == 0) damageArea(pos, radius + 3, damage, 3.0, true);
        world.spawnParticle(Particle.END_ROD, pos, pc(12), radius * .5, radius * .5, radius * .5, 0.15, null, true);
        if (phaseAge % 8 == 0) { sound(pos, Sound.BLOCK_BEACON_AMBIENT, 3f, 0.5f); shake(pos, 60, 0.6f, 6); }
    }

    private void boom() {
        Location c = pos.clone();
        damageArea(c, radius * 2.5, damage * 1.5, 4.0, true);
        wave(c, radius * 3, 24, 0.9f, Material.WHITE_CONCRETE);
        wave(c, radius * 2, 20, 0.6f, Material.PURPLE_CONCRETE);
        world.spawnParticle(Particle.EXPLOSION_EMITTER, c, 3, radius * .4, radius * .4, radius * .4, 0, null, true);
        sound(c, Sound.ENTITY_GENERIC_EXPLODE, 5f, 0.5f);
        shake(c, 100, 1f, 16);
    }
}
