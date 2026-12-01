package dev.godwand.packet;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerHurtAnimation;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerPlayerAbilities;
import dev.godwand.GodWandPlugin;
import org.bukkit.entity.Player;

/**
 * Bản PacketEvents: gửi gói tin trực tiếp (không đi qua sự kiện Bukkit) nên không kích hoạt plugin khác,
 * và hỗ trợ FOV punch. Class này CHỈ được nạp khi PacketEvents đã bật (xem PacketFx.create).
 * Tên wrapper có thể khác nhẹ giữa các bản PacketEvents - kiểm tra lại khi nâng version.
 */
public final class PacketEventsFx extends BukkitFx {

    public PacketEventsFx(GodWandPlugin plugin) {
        super(plugin);
        if (PacketEvents.getAPI() == null) throw new IllegalStateException("PacketEvents API chưa sẵn sàng");
    }

    @Override public String name() { return "PacketEvents"; }

    @Override
    protected void hurt(Player p, float yaw) {
        PacketEvents.getAPI().getPlayerManager().sendPacket(p, new WrapperPlayServerHurtAnimation(p.getEntityId(), yaw));
    }

    @Override
    public void fov(Player p, float modifier) {
        if (!plugin.settings().fov()) return;
        // fovModifier được client dùng như hệ số tốc độ -> chỉ ảnh hưởng hình ảnh, không đổi tốc độ thật trên server
        PacketEvents.getAPI().getPlayerManager().sendPacket(p, new WrapperPlayServerPlayerAbilities(
                p.isInvulnerable(), p.isFlying(), p.getAllowFlight(),
                p.getGameMode() == org.bukkit.GameMode.CREATIVE, p.getFlySpeed() / 2f, modifier));
    }

    @Override
    public void resetFov(Player p) { fov(p, p.getWalkSpeed()); }
}
