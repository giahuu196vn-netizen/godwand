package dev.godwand.command;

import dev.godwand.GodWandPlugin;
import dev.godwand.wand.SkillId;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

public final class GodWandCommand implements CommandExecutor, TabCompleter {
    private final GodWandPlugin plugin;

    public GodWandCommand(GodWandPlugin plugin) { this.plugin = plugin; }

    @Override
    public boolean onCommand(CommandSender s, Command cmd, String label, String[] a) {
        if (a.length == 0) { say(s, "/godwand <give [player]|reload|cast <skill>|cancel|stats|cleanup|selftest|restore|history>", NamedTextColor.YELLOW); return true; }
        switch (a[0].toLowerCase(Locale.ROOT)) {
            case "give" -> {
                Player t = a.length > 1 ? Bukkit.getPlayerExact(a[1]) : (s instanceof Player p ? p : null);
                if (t == null) { say(s, "Không tìm thấy người chơi.", NamedTextColor.RED); return true; }
                t.getInventory().addItem(plugin.wand().create());
                say(s, "Đã đưa God Wand cho " + t.getName(), NamedTextColor.GREEN);
            }
            case "reload" -> { plugin.reloadAll(); say(s, "Đã tải lại config.", NamedTextColor.GREEN); }
            case "cancel" -> {
                if (s instanceof Player p) { plugin.skills().cancel(p); say(s, "Đã huỷ kỹ năng.", NamedTextColor.GREEN); }
            }
            case "cast" -> {
                if (!(s instanceof Player p) || a.length < 2) { say(s, "/godwand cast <skill> (chỉ người chơi)", NamedTextColor.RED); return true; }
                SkillId id = SkillId.byKey(a[1]);
                if (id == null) { say(s, "Kỹ năng không tồn tại.", NamedTextColor.RED); return true; }
                String err = plugin.skills().cast(p, id);
                if (err != null) say(s, err, NamedTextColor.RED);
            }
            case "stats" -> {
                say(s, "Kỹ năng đang chạy: " + plugin.skills().activeCount() + " | Display: " + dev.godwand.core.Scope.total()
                        + " | Job block chờ: " + plugin.skills().queue().pending()
                        + " | Block đang khoá: " + dev.godwand.core.TerrainEditor.lockedTotal()
                        + " | Lịch sử bạn: " + (s instanceof Player pp ? plugin.history().size(pp.getUniqueId()) : 0)
                        + " | mspt: " + String.format("%.1f", Bukkit.getAverageTickTime()) + " | PacketFx: " + plugin.packetFx().name(), NamedTextColor.AQUA);
            }
            case "cleanup" -> {
                int n = 0;
                for (var w : Bukkit.getWorlds())
                    for (var d : w.getEntitiesByClass(org.bukkit.entity.Display.class))
                        if (d.getScoreboardTags().contains(dev.godwand.core.Fx.TAG)) { d.remove(); n++; }
                say(s, "Đã xoá " + n + " Display của God Wand (không đụng tới block; dùng /godwand cancel để khôi phục).", NamedTextColor.GREEN);
            }
            case "restore" -> {
                if (!(s instanceof Player p)) { say(s, "Chỉ người chơi.", NamedTextColor.RED); return true; }
                int n = plugin.history().restoreAllQueued(p.getUniqueId(), p.getWorld());
                say(s, "Đưa " + n + " block vào hàng đợi khôi phục (tức thì, không hiệu ứng).", NamedTextColor.GREEN);
            }
            case "history" -> {
                if (!(s instanceof Player p)) { say(s, "Chỉ người chơi.", NamedTextColor.RED); return true; }
                say(s, "Lịch sử địa hình của bạn: " + plugin.history().size(p.getUniqueId()) + " block (dùng chiêu Restoration để dựng lại).", NamedTextColor.AQUA);
            }
            case "selftest" -> {
                if (!(s instanceof Player p)) { say(s, "Chỉ người chơi.", NamedTextColor.RED); return true; }
                new dev.godwand.core.SelfTest(plugin, p).start();
            }
            default -> say(s, "Lệnh không hợp lệ.", NamedTextColor.RED);
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command cmd, String label, String[] a) {
        List<String> out = new ArrayList<>();
        if (a.length == 1) out.addAll(List.of("give", "reload", "cast", "cancel", "stats", "cleanup", "selftest", "restore", "history"));
        else if (a.length == 2 && a[0].equalsIgnoreCase("cast")) Arrays.stream(SkillId.values()).forEach(k -> out.add(k.key()));
        else if (a.length == 2 && a[0].equalsIgnoreCase("give")) Bukkit.getOnlinePlayers().forEach(p -> out.add(p.getName()));
        String pre = a[a.length - 1].toLowerCase(Locale.ROOT);
        out.removeIf(x -> !x.toLowerCase(Locale.ROOT).startsWith(pre));
        return out;
    }

    private void say(CommandSender s, String m, NamedTextColor c) { s.sendMessage(Component.text(m, c)); }
}
