package dev.godwand.skill;

import dev.godwand.GodWandPlugin;
import dev.godwand.core.Fx;
import dev.godwand.core.Util;
import dev.godwand.wand.SkillId;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.*;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.List;

/**
 * Block Dominion (video 5513/5517): đôi cánh dựng từ khối đất/cỏ/lá sau lưng, cho phép bay.
 * Chuột phải: lướt tới. Chuột trái: hạ cánh. Tự hết sau duration-ticks.
 */
public final class BlockWingsRun extends SkillRun {
    private final int duration = i("duration-ticks", 1200), feathers = i("feathers", 7), perFeather = i("blocks-per-feather", 5);
    private final double flySpeed = d("fly-speed", 0.2), dash = d("dash-speed", 2.2), dashDamage = d("dash-damage", 40);
    private final int dashCd = i("dash-cooldown-ticks", 25);

    private final BlockDisplay[][] wing = new BlockDisplay[2][feathers * perFeather];
    private final BlockData[] mats;
    private final boolean wasAllowed, wasFlying;
    private final float oldSpeed;
    private int dashReady;

    public BlockWingsRun(GodWandPlugin plugin, Player p) {
        super(plugin, p, SkillId.BLOCK_WINGS_FLIGHT);
        List<BlockData> list = new ArrayList<>();
        List<String> names = cfg.getStringList("blocks");
        if (names.isEmpty()) names = List.of("GRASS_BLOCK", "DIRT", "OAK_LEAVES", "COARSE_DIRT", "MOSS_BLOCK", "SPRUCE_LEAVES", "PODZOL", "DIRT");
        for (String n : names) {
            Material m = Material.matchMaterial(n);
            if (m != null && m.isBlock()) list.add(Bukkit.createBlockData(m));
        }
        if (list.isEmpty()) list.add(Bukkit.createBlockData(Material.DIRT));
        mats = list.toArray(new BlockData[0]);
        Location at = p.getLocation();
        for (int s = 0; s < 2; s++)
            for (int k = 0; k < wing[s].length; k++)
                wing[s][k] = Fx.block(scope, at, mats[(int) (Util.rnd() * mats.length)], 0.1f, 0.1f, 0.1f, new org.joml.Quaternionf(), 2);
        wasAllowed = p.getAllowFlight();
        wasFlying = p.isFlying();
        oldSpeed = p.getFlySpeed();
        GameMode gm = p.getGameMode();
        if (gm != GameMode.SPECTATOR) {
            p.setAllowFlight(true);
            p.setFlySpeed((float) Util.clamp(flySpeed, 0.02, 1.0));
            p.setFlying(true);
            p.setVelocity(new Vector(0, 0.9, 0));
        }
        sound(at, Sound.ENTITY_ENDER_DRAGON_FLAP, 2.5f, 0.7f);
        sound(at, Sound.BLOCK_GRASS_BREAK, 2f, 0.6f);
        p.sendActionBar(Component.text("Chuột phải: lướt | Chuột trái: hạ cánh", NamedTextColor.GREEN));
    }

    @Override public boolean acceptsInput() { return true; }

    @Override
    public void onUse() {
        if (age < dashReady) return;
        dashReady = age + dashCd;
        Location l = player.getLocation();
        player.setVelocity(l.getDirection().multiply(dash));
        damageArea(l.add(l.getDirection().multiply(4)), 7, dashDamage, 1.4, true);
        sound(l, Sound.ENTITY_ENDER_DRAGON_FLAP, 3f, 1.4f);
        world.spawnParticle(Particle.CLOUD, player.getLocation(), 25, 1.5, 1, 1.5, 0.1, null, true);
        for (int k = 0; k < 14; k++) swarm.debris(player.getLocation().add(Util.rnd(-3, 3), Util.rnd(-1, 2), Util.rnd(-3, 3)),
                mats[(int) (Util.rnd() * mats.length)], new Vector(Util.rnd(-.2, .2), Util.rnd(-.1, .1), Util.rnd(-.2, .2)), 30);
    }

    @Override
    protected void onEnd(boolean cancelled) {
        GameMode gm = player.getGameMode();
        if (gm != GameMode.SPECTATOR) {
            player.setFlySpeed(oldSpeed);
            if (gm != GameMode.CREATIVE) {
                if (!wasAllowed) { player.setFlying(false); player.setAllowFlight(false); }
                else if (!wasFlying) player.setFlying(false);
            }
        }
        player.setFallDistance(0);
        player.addPotionEffect(new PotionEffect(PotionEffectType.SLOW_FALLING, 200, 0, false, false, false));
    }

    @Override
    protected boolean onTick() {
        if (age >= duration) return true;
        Location pl = player.getLocation();
        double yaw = Math.toRadians(pl.getYaw());
        Vector fwd = new Vector(-Math.sin(yaw), 0, Math.cos(yaw));
        Vector back = fwd.clone().multiply(-1);
        Vector right = new Vector(-Math.cos(yaw), 0, -Math.sin(yaw));
        Location shoulder = pl.clone().add(0, 1.25, 0).add(back.clone().multiply(0.35));
        double flap = Math.sin(age * (player.isFlying() ? 0.22 : 0.08)) * 0.4;
        float yawF = (float) -yaw;
        for (int s = 0; s < 2; s++) {
            double side = s == 0 ? 1 : -1;
            for (int f = 0; f < feathers; f++) {
                double u = f / (double) Math.max(1, feathers - 1);
                double theta = Math.toRadians(70) - u * Math.toRadians(115) + flap;
                Vector dir = right.clone().multiply(side * Math.cos(theta)).add(new Vector(0, Math.sin(theta), 0)).add(back.clone().multiply(0.3 + u * 0.35));
                double len = 1.2 + 2.6 * Math.sin(Math.PI * (0.25 + 0.75 * u));
                for (int j = 0; j < perFeather; j++) {
                    double dist = 0.9 + j * (len / perFeather) * 1.25;
                    float size = (float) Math.max(0.3, 0.95 - j * 0.12);
                    Fx.boxYaw(wing[s][f * perFeather + j], shoulder.clone().add(dir.clone().multiply(dist)), size, size, size, yawF, 2);
                }
            }
        }
        if (age % 3 == 0) {
            Location tip = shoulder.clone().add(right.clone().multiply((age % 6 == 0 ? 1 : -1) * 4.5)).add(0, 1, 0);
            swarm.debris(tip, mats[(int) (Util.rnd() * mats.length)], new Vector(Util.rnd(-.03, .03), -0.02, Util.rnd(-.03, .03)), 26);
        }
        if (age % 10 == 0) sound(pl, Sound.ENTITY_PHANTOM_FLAP, 1.2f, 0.7f);
        player.setFallDistance(0);
        if (age % 20 == 0) player.sendActionBar(Component.text("Cánh: " + Math.max(0, (duration - age) / 20) + "s", NamedTextColor.GREEN));
        return false;
    }
}
