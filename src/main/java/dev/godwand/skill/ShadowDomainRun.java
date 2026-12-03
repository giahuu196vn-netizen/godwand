package dev.godwand.skill;

import dev.godwand.GodWandPlugin;
import dev.godwand.core.Fx;
import dev.godwand.core.RingFx;
import dev.godwand.core.Util;
import dev.godwand.wand.SkillId;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.*;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Vector;

/**
 * Shadow Domain Spread: đổi sang thanh kiếm tối màu (ItemDisplay trên tay), vòng ma pháp tím dưới chân,
 * sét/tia tím chạy lan khắp mặt đất và bầu trời, các khung ma pháp tím bao trùm vùng rộng, trời nhuốm tím.
 */
public final class ShadowDomainRun extends SkillRun {
    private final int duration = i("duration-ticks", 240), spreadStart = i("spread-start-ticks", 40);
    private final double maxR = d("spread-radius", 70), frameDist = d("frame-distance", 32), frameR = d("frame-radius", 14);
    private final int frames = i("frames", 6), boltsPerTick = i("bolts-per-tick", 4);
    private final double boltDamage = d("bolt-damage", 40);

    private final RingFx ringA, ringB;
    private final RingFx[] frame;
    private final ItemDisplay sword;
    private final Location center;

    public ShadowDomainRun(GodWandPlugin plugin, Player p) {
        super(plugin, p, SkillId.SHADOW_DOMAIN_SPREAD);
        center = p.getLocation().clone();
        Location flat = center.clone().add(0, 0.06, 0);
        ringA = new RingFx(scope, pc(32), 0.2f, Bukkit.createBlockData(Material.PURPLE_CONCRETE), flat);
        ringB = new RingFx(scope, pc(24), 0.14f, Bukkit.createBlockData(Material.MAGENTA_CONCRETE), flat);
        frame = new RingFx[pc(frames)];
        for (int k = 0; k < frame.length; k++) frame[k] = new RingFx(scope, pc(28), 0.18f, Bukkit.createBlockData(k % 2 == 0 ? Material.PURPLE_CONCRETE : Material.BLUE_CONCRETE), flat);
        sword = Fx.item(scope, center, new ItemStack(Material.NETHERITE_SWORD), 0.1f, 2);
        sound(center, Sound.BLOCK_END_PORTAL_SPAWN, 3f, 0.5f);
        sound(center, Sound.ENTITY_WITHER_SPAWN, 2f, 0.6f);
    }

    @Override protected void onEnd(boolean cancelled) {
        for (Player p : playersNear(center, 250)) { p.resetPlayerTime(); plugin.packetFx().resetFov(p); }
    }

    @Override
    protected boolean onTick() {
        if (age >= duration) return true;
        double rot = age * 0.05;
        double open = Util.easeOut(Math.min(1, age / 40.0));
        double fade = age > duration - 40 ? (duration - age) / 40.0 : 1;
        Location flat = center.clone().add(0, 0.06, 0);
        ringA.update(flat, 7 * open * fade, rot, 0, 0, 0.2f, 2);
        ringB.update(flat, 4.5 * open * fade, -rot * 1.5, 0, 0, 0.14f, 2);
        Fx.aimItem(sword, player.getLocation().add(0, 3.2 + Math.sin(age * 0.1) * 0.2, 0), new Vector(0, 1, 0), (float) (3.0 * open * fade + 0.1), 2);
        if (age > spreadStart) spread((age - spreadStart) / (double) (duration - spreadStart - 40), fade);
        if (age % 10 == 0) darken(center, 160, 16000 + (long) (Math.sin(age * 0.05) * 800));
        if (age % 8 == 0) for (Player p : playersNear(center, 160)) plugin.packetFx().tint(p, TextColor.color(0x7A2CFF), age > 100 ? 2 : 1, 2, 8, 8);
        if (age % 4 == 0) shake(center, 60, 0.2f, 4);
        if (age % 14 == 0) sound(center, Sound.BLOCK_BEACON_AMBIENT, 3f, 0.5f);
        return false;
    }

    private void spread(double p, double fade) {
        double e = Util.easeOut(Math.min(1, p * 1.6)), rot = age * 0.02;
        for (int k = 0; k < frame.length; k++) {
            double a = k * Util.TAU / frame.length + rot;
            Location fc = center.clone().add(Math.cos(a) * frameDist * e, frameR * 0.9, Math.sin(a) * frameDist * e);
            frame[k].update(fc, frameR * e * fade + 0.2, age * 0.04 * (k % 2 == 0 ? 1 : -1), Math.PI / 2, -a + Math.PI / 2, 0.18f, 2);
        }
        for (int n = 0; n < pc(boltsPerTick); n++) {
            double a = Util.rnd() * Util.TAU, len = maxR * e * Util.rnd(0.3, 1.0);
            double ex = center.getX() + Math.cos(a) * len, ez = center.getZ() + Math.sin(a) * len;
            if (!world.isChunkLoaded((int) Math.floor(ex) >> 4, (int) Math.floor(ez) >> 4)) continue;
            Location end = new Location(world, ex, groundY((int) Math.floor(ex), (int) Math.floor(ez)) + 1, ez);
            Fx.bolt(center.clone().add(0, 0.4, 0), end, 12, 3.0, Color.fromRGB(200, 120, 255), Color.fromRGB(90, 40, 255));
            if (n == 0) Fx.bolt(end, end.clone().add(Util.rnd(-4, 4), Util.rnd(25, 45), Util.rnd(-4, 4)), 8, 3.0, Color.fromRGB(230, 170, 255), Color.WHITE);
            if (age % 10 == 0 && n == 0) { damageArea(end, 4, boltDamage, 1.2, true); sound(end, Sound.ENTITY_LIGHTNING_BOLT_IMPACT, 1.5f, 1.4f); }
        }
        if (age % 20 == 0) wave(center, maxR * 0.7, 36, 0.3f, Material.PURPLE_CONCRETE);
        if (age % 3 == 0) world.spawnParticle(Particle.PORTAL, center.clone().add(0, 2, 0), pc(40), 12, 6, 12, 0.5, null, true);
    }
}
