package dev.godwand.packet;

import dev.godwand.GodWandPlugin;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.entity.Player;

/** Lớp trừu tượng cho hiệu ứng "màn hình": rung camera, FOV punch, phủ màu. */
public interface PacketFx {

    String name();

    /** Rung camera (nghiêng nhẹ) {@code ticks} tick với cường độ 0..1. */
    void shake(Player p, float intensity, int ticks);

    /** FOV modifier (1.0 = bình thường; 0.8 = zoom in). */
    void fov(Player p, float modifier);

    void resetFov(Player p);

    /** Phủ màu toàn màn hình (cần glyph overlay trong resource pack). level 0..3 = độ đậm. */
    void tint(Player p, TextColor color, int level, int fadeInTicks, int stayTicks, int fadeOutTicks);

    static PacketFx create(GodWandPlugin plugin) {
        if (plugin.settings().packetFx() && plugin.getServer().getPluginManager().isPluginEnabled("packetevents")) {
            try {
                return new PacketEventsFx(plugin);
            } catch (Throwable t) {
                plugin.getLogger().warning("PacketEvents có mặt nhưng không khởi tạo được, dùng fallback Bukkit: " + t);
            }
        }
        return new BukkitFx(plugin);
    }
}
