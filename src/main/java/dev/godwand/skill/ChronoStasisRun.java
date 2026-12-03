package dev.godwand.skill;

import dev.godwand.GodWandPlugin;
import dev.godwand.core.RingFx;
import dev.godwand.core.Util;
import dev.godwand.wand.SkillId;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.*;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;

/**
 * Chrono Stasis Cage: khi Ultimate sẵn sàng, khung cảnh chuyển tông xám/tối sao, mọi mục tiêu trong bán kính
 * bị ngưng đọng (tắt AI) và nhốt trong khối lập phương viền sáng. Chuột phải để giải phóng sớm.
 */
public final class ChronoStasisRun extends SkillRun {
    private final int duration = i("duration-ticks", 300), maxTargets = i("max-targets", 12);
    private final double radius = d("radius", 30);

    private final ChronoCages cages;
    private final RingFx ringA, ringB;
    private final Location center;

    public ChronoStasisRun(GodWandPlugin plugin, Player p) {
        super(plugin, p, SkillId.CHRONO_STASIS_CAGE);
        center = p.getLocation().clone();
        cages = new ChronoCages(scope, world);
        ringA = new RingFx(scope, pc(32), 0.18f, Bukkit.createBlockData(Material.YELLOW_CONCRETE), center);
        ringB = new RingFx(scope, pc(24), 0.14f, Bukkit.createBlockData(Material.WHITE_CONCRETE), center);
        int n = 0;
        for (LivingEntity le : world.getNearbyLivingEntities(center, radius)) {
            if (n >= pc(maxTargets)) break;
            if (le.equals(p) || le instanceof ArmorStand) continue;
            if (le instanceof Player && !hitPlayers()) continue;
            cages.add(le);
            n++;
        }
        p.sendActionBar(Component.text("Chronomancy's Ultimate is finally ready!", NamedTextColor.GOLD));
        sound(center, Sound.BLOCK_BEACON_DEACTIVATE, 3f, 0.6f);
        sound(center, Sound.BLOCK_PORTAL_AMBIENT, 2f, 0.5f);
    }

    @Override public boolean acceptsInput() { return true; }
    @Override public void onUse() { end(false); }

    @Override
    protected void onEnd(boolean cancelled) {
        cages.release();
        for (Player p : playersNear(center, 200)) p.resetPlayerTime();
    }

    @Override
    protected boolean onTick() {
        if (age >= duration) return true;
        double e = Util.easeOut(Math.min(1, age / 20.0)), rot = age * 0.05;
        Location pl = player.getLocation().add(0, 0.08, 0);
        ringA.update(pl, 4 * e, rot, 0, 0, 0.18f, 2);
        ringB.update(pl, 2.6 * e, -rot * 1.4, 0, 0, 0.14f, 2);
        if (age % 5 == 0) cages.update();
        if (age % 10 == 0) darken(center, 120, 18500);
        if (age % 10 == 0) for (Player p : playersNear(center, 100)) plugin.packetFx().tint(p, TextColor.color(0x8A8F99), 2, 2, 14, 6);
        if (age % 3 == 0) world.spawnParticle(Particle.END_ROD, pl.clone().add(0, 1, 0), pc(3), 3, 2, 3, 0.01, null, true);
        if (age % 40 == 0) sound(center, Sound.BLOCK_BEACON_AMBIENT, 1.5f, 0.5f);
        if (age % 20 == 0) player.sendActionBar(Component.text("Thời gian ngưng đọng: " + (duration - age) / 20 + "s | Chuột phải: giải phóng", NamedTextColor.GRAY));
        return false;
    }
}
