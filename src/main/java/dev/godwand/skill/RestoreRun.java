package dev.godwand.skill;

import dev.godwand.GodWandPlugin;
import dev.godwand.core.Fx;
import dev.godwand.core.TerrainHistory;
import dev.godwand.core.Util;
import dev.godwand.wand.SkillId;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.title.Title;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * Restoration: chiêu riêng dựng lại địa hình do các kỹ năng khác phá (lịch sử của chính người dùng).
 * Một vòng sóng xanh lục nở ra từ chân người chơi; khối đất rơi xuống lấp đầy hố, hầm, miệng núi lửa
 * theo từng batch/tick (không giật lag), kèm cơ chế đẩy thực thể bị kẹt ra khỏi block.
 */
public final class RestoreRun extends SkillRun {
    private final double speed = d("speed", 3.0), radius = d("radius", 250);
    private final Location center;
    private final List<TerrainHistory.Entry> list;
    private int idx, fallingThisTick;
    private double r;
    private boolean empty;
    private final int total;

    public RestoreRun(GodWandPlugin plugin, Player p) {
        super(plugin, p, SkillId.TERRA_RESTORE);
        center = p.getLocation().clone();
        list = plugin.history().take(p.getUniqueId(), world, center, radius);
        total = list.size();
        empty = list.isEmpty();
        if (empty) {
            p.sendActionBar(Component.text("Không có gì để phục hồi quanh bạn.", NamedTextColor.GRAY));
        } else {
            p.showTitle(Title.title(Component.text("RESTORATION", TextColor.color(0x7CFF9E)),
                    Component.text(total + " block", NamedTextColor.GRAY),
                    Title.Times.times(Duration.ofMillis(150), Duration.ofMillis(1200), Duration.ofMillis(300))));
            sound(center, Sound.BLOCK_BEACON_ACTIVATE, 2f, 1.4f);
            wave(center, 18, 14, 0.3f, Material.LIME_CONCRETE);
        }
    }

    @Override
    protected boolean onTick() {
        if (empty) return true;
        r += speed * (1 + age / 40.0);
        fallingThisTick = 0;
        List<TerrainHistory.Entry> batch = new ArrayList<>();
        while (idx < list.size() && list.get(idx).dist() <= r) batch.add(list.get(idx++));
        if (!batch.isEmpty()) plugin.history().restore(world, player.getUniqueId(), batch, this::blockFx);

        ring();
        double prog = total == 0 ? 1 : idx / (double) total;
        if (age % 3 == 0) sound(center, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1.5f, (float) (0.6 + prog * 1.4));
        if (age % 2 == 0) {
            int cap = 0;
            for (LivingEntity e : world.getNearbyLivingEntities(center, Math.min(r + 4, radius))) {
                unbury(e);
                if (++cap > 300) break;
            }
        }
        player.sendActionBar(Component.text("Phục hồi " + (int) (prog * 100) + "%", TextColor.color(0x7CFF9E)));
        boolean done = idx >= list.size() && plugin.skills().queue().pending() == 0;
        if (done) {
            sound(center, Sound.ENTITY_PLAYER_LEVELUP, 2f, 1.2f);
            world.spawnParticle(Particle.HAPPY_VILLAGER, center.clone().add(0, 1, 0), 60, 3, 1.5, 3, 0, null, true);
        }
        return done || age > 3000;
    }

    private void ring() {
        int n = (int) Util.clamp(r * 3, 24, 160);
        for (int k = 0; k < n; k++) {
            double a = k * Util.TAU / n + age * 0.05;
            int x = (int) Math.floor(center.getX() + Math.cos(a) * r), z = (int) Math.floor(center.getZ() + Math.sin(a) * r);
            if (!world.isChunkLoaded(x >> 4, z >> 4)) continue;
            Location l = new Location(world, x + .5, groundY(x, z) + 1.2, z + .5);
            Fx.dustT(l, Color.fromRGB(120, 255, 160), Color.WHITE, 1.5f, 1, 0.05);
            if (k % 5 == 0) world.spawnParticle(Particle.END_ROD, l, 1, .1, .6, .1, 0.02, null, true);
        }
    }

    private void blockFx(Block bl) {
        Location top = bl.getLocation().add(.5, 1.05, .5);
        if (Util.rnd() < 0.18) Fx.dustT(top, Color.fromRGB(120, 255, 160), Color.WHITE, 1.2f, 1, 0.2);
        if (fallingThisTick < 22 && Util.rnd() < 0.05) {
            fallingThisTick++;
            swarm.debris(bl.getLocation().add(.5, 5.5, .5), bl.getBlockData(), new Vector(0, -0.45, 0), 7);
        }
    }

    @Override
    protected void onEnd(boolean cancelled) {
        // bị huỷ giữa chừng: vẫn dựng nốt phần còn lại (đã lấy khỏi lịch sử)
        if (!empty && idx < list.size()) {
            plugin.history().restore(world, player.getUniqueId(), new ArrayList<>(list.subList(idx, list.size())), null);
        }
    }
}
