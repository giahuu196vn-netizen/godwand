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
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;

import java.time.Duration;
import java.util.List;

/**
 * Hollow Purple (video 5519): quả cầu xanh (Lapse) và đỏ (Reversal) hai bên, hợp nhất thành quả cầu tím,
 * chuột phải để bắn "RELEASED!" - quả cầu tím xoá sạch mọi thứ trên đường bay.
 */
public final class HollowPurpleRun extends SkillRun {
    private enum Phase { CHARGE, MERGE, READY, FIRE, BOOM, WAIT }

    /** Quả cầu năng lượng: 3 khối xoay lệch + 2 vỏ kính. */
    private final class Orb {
        final BlockDisplay[] core = new BlockDisplay[3], shell = new BlockDisplay[2];

        Orb(Material m, Material glass, Location at) {
            for (int k = 0; k < 3; k++) core[k] = Fx.bright(Fx.block(scope, at, Bukkit.createBlockData(m), 0.1f, 0.1f, 0.1f, new Quaternionf(), 1));
            for (int k = 0; k < 2; k++) shell[k] = Fx.bright(Fx.block(scope, at, Bukkit.createBlockData(glass), 0.1f, 0.1f, 0.1f, new Quaternionf(), 1));
        }

        void update(Location c, float size) {
            float t = age * 0.11f;
            for (int k = 0; k < 3; k++) Fx.cube(core[k], c, size * 0.62f, t * (1 + k * 0.4f) + k, t * 0.7f + k * 2, k * 1.1f - t * 0.5f, 2);
            for (int k = 0; k < 2; k++) Fx.cube(shell[k], c, size * (1.0f + k * 0.28f), -t * 0.6f + k, t * 0.4f, t * 0.3f * (k + 1), 2);
        }
    }

    private final int chargeTicks = i("charge-ticks", 50), mergeTicks = i("merge-ticks", 40), readyMax = i("ready-max-ticks", 200);
    private final double radius = d("radius", 9), speed = d("speed", 1.8), range = d("range", 150), sep = d("orb-separation", 6);
    private final double damage = d("damage", 220), restoreDelayD = d("restore-delay-ticks", 200);

    private final Orb blue, red, purple;
    private Phase phase = Phase.CHARGE;
    private int phaseAge;
    private Location pos;
    private Vector dir;
    private double travelled;
    private int carved;

    public HollowPurpleRun(GodWandPlugin plugin, Player p) {
        super(plugin, p, SkillId.HOLLOW_PURPLE);
        Location at = anchor();
        blue = new Orb(Material.LIGHT_BLUE_CONCRETE, Material.BLUE_STAINED_GLASS, at);
        red = new Orb(Material.RED_CONCRETE, Material.RED_STAINED_GLASS, at);
        purple = new Orb(Material.PURPLE_CONCRETE, Material.MAGENTA_STAINED_GLASS, at);
        sound(at, Sound.BLOCK_BEACON_ACTIVATE, 3f, 0.6f);
    }

    private Location anchor() { return player.getEyeLocation().add(player.getEyeLocation().getDirection().multiply(7)).add(0, 0.5, 0); }

    private Vector right() {
        double y = Math.toRadians(player.getLocation().getYaw());
        return new Vector(-Math.cos(y), 0, -Math.sin(y));
    }

    @Override public boolean acceptsInput() { return phase == Phase.READY; }

    @Override
    public void onUse() {
        if (phase != Phase.READY) return;
        launch();
    }

    @Override protected void onEnd(boolean cancelled) { finishTerrain(bl -> { }); }

    @Override
    protected boolean onTick() {
        phaseAge++;
        switch (phase) {
            case CHARGE -> {
                double p = Math.min(1, phaseAge / (double) chargeTicks), e = Util.easeOut(p);
                Location a = anchor();
                Vector r = right();
                float size = (float) (0.5 + 2.2 * e);
                drawOrb(blue, a.clone().add(r.clone().multiply(-sep)).add(0, Math.sin(age * 0.2) * .3, 0), size, Color.fromRGB(80, 170, 255), Color.WHITE);
                drawOrb(red, a.clone().add(r.clone().multiply(sep)).add(0, Math.cos(age * 0.2) * .3, 0), size, Color.fromRGB(255, 60, 60), Color.WHITE);
                if (age % 8 == 0) sound(a, Sound.BLOCK_AMETHYST_BLOCK_RESONATE, 2f, (float) (0.6 + p));
                if (phaseAge == chargeTicks / 2) player.showTitle(Title.title(Component.text("Lapse", TextColor.color(0x55AAFF)), Component.text("Reversal", TextColor.color(0xFF5555)),
                        Title.Times.times(Duration.ofMillis(100), Duration.ofMillis(900), Duration.ofMillis(200))));
                if (phaseAge >= chargeTicks) { phase = Phase.MERGE; phaseAge = 0; }
            }
            case MERGE -> {
                double p = Math.min(1, phaseAge / (double) mergeTicks), e = Util.easeIn(p);
                Location a = anchor();
                Vector r = right();
                float size = (float) (2.7 + 0.8 * e);
                Location lb = a.clone().add(r.clone().multiply(-sep * (1 - e)));
                Location lr = a.clone().add(r.clone().multiply(sep * (1 - e)));
                drawOrb(blue, lb, size, Color.fromRGB(80, 170, 255), Color.WHITE);
                drawOrb(red, lr, size, Color.fromRGB(255, 60, 60), Color.WHITE);
                Fx.bolt(lb, lr, 7, 1.2, Color.fromRGB(120, 200, 255), Color.fromRGB(255, 90, 90));
                if (age % 3 == 0) shake(a, 40, (float) (0.2 + p * 0.5), 4);
                if (phaseAge >= mergeTicks) {
                    phase = Phase.READY; phaseAge = 0;
                    removeOrb(blue); removeOrb(red);
                    sound(a, Sound.ENTITY_GENERIC_EXPLODE, 3f, 0.7f);
                    sound(a, Sound.ENTITY_LIGHTNING_BOLT_THUNDER, 3f, 0.6f);
                    world.spawnParticle(Particle.END_ROD, a, 60, 2, 2, 2, 0.5, null, true);
                    wave(player.getLocation(), 14, 14, 0.3f, Material.PURPLE_CONCRETE);
                    player.sendActionBar(Component.text("Chuột phải: RELEASED!", NamedTextColor.LIGHT_PURPLE));
                }
            }
            case READY -> {
                Location a = anchor();
                float size = (float) (4.5 + Math.sin(age * 0.4) * 0.4);
                drawOrb(purple, a, size, Color.fromRGB(190, 90, 255), Color.WHITE);
                lightning(a, 3.5);
                if (age % 10 == 0) sound(a, Sound.BLOCK_BEACON_AMBIENT, 2.5f, 0.5f);
                if (age % 4 == 0) shake(a, 40, 0.3f, 4);
                if (phaseAge >= readyMax) launch();
            }
            case FIRE -> { return fly(); }
            case BOOM -> {
                if (phaseAge == 1) boom();
                if (phaseAge >= 20) { scope.clear(); phase = Phase.WAIT; phaseAge = 0; }
            }
            case WAIT -> { return phaseAge >= restoreWait((int) restoreDelayD); }
        }
        return false;
    }

    private void drawOrb(Orb o, Location c, float size, Color c1, Color c2) {
        o.update(c, size);
        if (age % 2 == 0) for (Vector v : Util.sphere(36)) Fx.dustT(c.clone().add(v.clone().multiply(size * 0.72)), c1, c2, 1.5f, 1, 0.03);
        if (age % 3 == 0) Fx.dustT(c, c2, c1, 2.6f, 3, size * 0.25);
    }

    private void removeOrb(Orb o) {
        for (BlockDisplay d : o.core) scope.remove(d);
        for (BlockDisplay d : o.shell) scope.remove(d);
    }

    private void lightning(Location c, double r) {
        if (age % 2 != 0) return;
        for (int k = 0; k < 2; k++) {
            Vector v = Util.sphere(40).get((int) (Util.rnd() * 40)).clone();
            Fx.bolt(c, c.clone().add(v.multiply(r + Util.rnd() * 3)), 6, 1.5, Color.fromRGB(230, 170, 255), Color.WHITE);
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

    /** @return true khi phải dừng ngay. */
    private boolean fly() {
        pos.add(dir.clone().multiply(speed));
        travelled += speed;
        if (pos.getY() < world.getMinHeight() + 2 || pos.getY() > world.getMaxHeight() - 2 || travelled > range || !chunksLoaded(pos, radius + 2)) {
            phase = Phase.BOOM; phaseAge = 0;
            return false;
        }
        drawOrb(purple, pos, (float) (radius * 1.5), Color.fromRGB(190, 90, 255), Color.WHITE);
        lightning(pos, radius);
        List<Block> blocks = sphereSolid(pos, radius, 1.0);
        if (!blocks.isEmpty()) {
            carved += blocks.size();
            Location c = pos.clone();
            terrain.carve(blocks, rem -> {
                if (Util.rnd() < 0.015) swarm.debris(rem.block().getLocation().add(.5, .5, .5), rem.data(),
                        debrisVelocity(c, rem.block().getLocation(), 1.2, 1.2), 30);
            });
        }
        if (phaseAge % 3 == 0) damageArea(pos, radius + 3, damage, 3.0, true);
        world.spawnParticle(Particle.END_ROD, pos, 12, radius * .5, radius * .5, radius * .5, 0.15, null, true);
        if (phaseAge % 8 == 0) { sound(pos, Sound.BLOCK_BEACON_AMBIENT, 3f, 0.5f); shake(pos, 60, 0.6f, 6); }
        return false;
    }

    private void boom() {
        Location c = pos.clone();
        damageArea(c, radius * 2.5, damage * 1.5, 4.0, true);
        wave(c, radius * 3, 24, 0.9f, Material.WHITE_CONCRETE);
        wave(c, radius * 2, 20, 0.6f, Material.PURPLE_CONCRETE);
        world.spawnParticle(Particle.EXPLOSION_EMITTER, c, 3, radius * .4, radius * .4, radius * .4, 0, null, true);
        world.spawnParticle(Particle.END_ROD, c, 120, radius, radius, radius, 0.8, null, true);
        sound(c, Sound.ENTITY_GENERIC_EXPLODE, 5f, 0.5f);
        shake(c, 100, 1f, 16);
    }
}
