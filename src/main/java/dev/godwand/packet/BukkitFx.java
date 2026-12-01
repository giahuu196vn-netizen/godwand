package dev.godwand.packet;

import dev.godwand.GodWandPlugin;
import dev.godwand.wand.WheelManager;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.time.Duration;
import java.util.concurrent.ThreadLocalRandom;

/** Fallback thuần Bukkit: rung = hurt animation, tint = title glyph (cần pack), FOV = không hỗ trợ. */
public class BukkitFx implements PacketFx {

    protected final GodWandPlugin plugin;

    public BukkitFx(GodWandPlugin plugin) { this.plugin = plugin; }

    @Override public String name() { return "Bukkit-fallback"; }

    /** Điểm cắm cho PacketEvents: gửi 1 nhịp nghiêng camera. */
    protected void hurt(Player p, float yaw) { p.sendHurtAnimation(yaw); }

    @Override
    public void shake(Player p, float intensity, int ticks) {
        if (!plugin.settings().shake() || intensity <= 0) return;
        final int period = intensity > 0.6f ? 2 : 3;
        Bukkit.getScheduler().runTaskTimer(plugin, new java.util.function.Consumer<org.bukkit.scheduler.BukkitTask>() {
            int t = 0;
            @Override public void accept(org.bukkit.scheduler.BukkitTask task) {
                if (!p.isOnline() || t >= ticks) { task.cancel(); return; }
                if (t % period == 0) hurt(p, ThreadLocalRandom.current().nextFloat() * 360f * intensity);
                t++;
            }
        }, 0L, 1L);
    }

    @Override public void fov(Player p, float modifier) { }
    @Override public void resetFov(Player p) { }

    @Override
    public void tint(Player p, TextColor color, int level, int in, int stay, int out) {
        if (!plugin.settings().glyphWheel()) return; // overlay glyph nằm trong resource pack
        char glyph = (char) (0xE300 + Math.max(0, Math.min(3, level)));
        p.showTitle(Title.title(Component.text(String.valueOf(glyph)).font(WheelManager.FONT).color(color), Component.empty(),
                Title.Times.times(Duration.ofMillis(in * 50L), Duration.ofMillis(stay * 50L), Duration.ofMillis(out * 50L))));
    }
}
