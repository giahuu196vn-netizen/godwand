package dev.godwand.listener;

import dev.godwand.GodWandPlugin;
import dev.godwand.skill.SkillRun;
import dev.godwand.wand.SkillId;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.*;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

import java.util.HexFormat;

/** Nhận input: F = mở/xác nhận vòng chọn, chuột phải = dùng, Shift+chuột phải = đổi nhanh, chuột trái = huỷ/dừng. */
public final class WandListener implements Listener {
    private final GodWandPlugin plugin;

    public WandListener(GodWandPlugin plugin) { this.plugin = plugin; }

    @EventHandler
    public void onSwap(PlayerSwapHandItemsEvent e) {
        Player p = e.getPlayer();
        if (!plugin.wand().isWand(e.getOffHandItem())) return; // vật phẩm vừa được chuyển sang tay phụ = wand đang cầm
        e.setCancelled(true);
        if (plugin.wheel().isOpen(p)) plugin.wheel().confirm(p);
        else plugin.wheel().open(p);
    }

    @EventHandler
    public void onHeld(PlayerItemHeldEvent e) {
        Player p = e.getPlayer();
        if (!plugin.wheel().isOpen(p)) return;
        e.setCancelled(true);
        int diff = e.getNewSlot() - e.getPreviousSlot();
        if (diff > 4) diff -= 9;
        if (diff < -4) diff += 9;
        plugin.wheel().scroll(p, Integer.signum(diff));
    }

    @EventHandler
    public void onInteract(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND) return;
        ItemStack item = e.getItem();
        if (!plugin.wand().isWand(item)) return;
        Player p = e.getPlayer();
        Action a = e.getAction();
        if (a == Action.PHYSICAL) return;
        e.setCancelled(true);

        boolean left = a == Action.LEFT_CLICK_AIR || a == Action.LEFT_CLICK_BLOCK;
        SkillRun run = plugin.skills().get(p);
        if (left) {
            if (plugin.wheel().isOpen(p)) plugin.wheel().cancel(p);
            else if (run != null) { if (!(run.acceptsInput() && run.onLeft())) run.stop(); }
            return;
        }
        if (plugin.wheel().isOpen(p)) { plugin.wheel().confirm(p); return; }
        if (run != null) {
            if (run.acceptsInput()) run.onUse();
            else if (run.toggles()) run.stop();
            else msg(p, "Kỹ năng đang chạy (chuột trái để huỷ).");
            return;
        }
        if (p.isSneaking()) { plugin.wheel().quickCycle(p, 1); return; }

        SkillId id = plugin.wand().skill(item);
        long left_ms = plugin.wand().cooldownUntil(p, id) - System.currentTimeMillis();
        if (left_ms > 0) {
            p.sendActionBar(Component.text(id.display() + " hồi chiêu: " + String.format("%.1fs", left_ms / 1000.0), NamedTextColor.RED));
            return;
        }
        String err = plugin.skills().cast(p, id);
        if (err != null) { msg(p, err); return; }
        long cd = (long) (plugin.getConfig().getDouble(id.configPath() + ".cooldown-seconds", 5) * 1000);
        plugin.wand().setCooldown(p, id, System.currentTimeMillis() + cd);
    }

    @EventHandler public void onQuit(PlayerQuitEvent e) { cleanup(e.getPlayer()); }
    @EventHandler public void onDeath(PlayerDeathEvent e) { cleanup(e.getEntity()); }
    @EventHandler public void onWorld(PlayerChangedWorldEvent e) { cleanup(e.getPlayer()); }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        var c = plugin.getConfig();
        if (!c.getBoolean("resource-pack.enabled", false)) return;
        String url = c.getString("resource-pack.url", "");
        String sha = c.getString("resource-pack.sha1", "");
        if (url.isEmpty()) return;
        try {
            byte[] hash = sha.isEmpty() ? null : HexFormat.of().parseHex(sha);
            if (hash != null) e.getPlayer().setResourcePack(url, hash, c.getBoolean("resource-pack.required", false));
            else e.getPlayer().setResourcePack(url);
        } catch (IllegalArgumentException ex) {
            plugin.getLogger().warning("resource-pack.sha1 không hợp lệ: " + ex.getMessage());
        }
    }

    private void cleanup(Player p) {
        plugin.wheel().cancel(p);
        plugin.skills().cancel(p);
    }

    private void msg(Player p, String s) { p.sendActionBar(Component.text(s, NamedTextColor.RED)); }
}
