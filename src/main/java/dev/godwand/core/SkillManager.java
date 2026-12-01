package dev.godwand.core;

import dev.godwand.GodWandPlugin;
import dev.godwand.skill.SkillRun;
import dev.godwand.wand.SkillId;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/** Một vòng lặp 1 tick duy nhất cho mọi kỹ năng + hàng đợi block toàn cục. */
public final class SkillManager {
    private final GodWandPlugin plugin;
    private final Map<UUID, SkillRun> runs = new HashMap<>();
    private final BlockQueue queue = new BlockQueue();
    private BukkitTask task;

    public SkillManager(GodWandPlugin plugin) { this.plugin = plugin; }

    public BlockQueue queue() { return queue; }
    public int activeCount() { return runs.size(); }

    public void start() { task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1L, 1L); }

    public SkillRun get(Player p) { return runs.get(p.getUniqueId()); }

    /** @return lý do thất bại, hoặc null nếu bắt đầu thành công. */
    public String cast(Player p, SkillId id) {
        if (runs.containsKey(p.getUniqueId())) return "Đang dùng kỹ năng khác";
        if (!plugin.getConfig().getBoolean(id.configPath() + ".enabled", true)) return "Kỹ năng đang tắt";
        if (!plugin.settings().worldAllowed(p.getWorld().getName())) return "World này không cho phép";
        if (!p.hasPermission("godwand.use") || !p.hasPermission("godwand.skill." + id.key())
                && !p.hasPermission("godwand.skill.*")) return "Bạn không có quyền";
        SkillRun run = SkillFactory.create(plugin, p, id);
        runs.put(p.getUniqueId(), run);
        return null;
    }

    public void cancel(Player p) {
        SkillRun r = runs.remove(p.getUniqueId());
        if (r != null) r.end(true);
    }

    private void tick() {
        for (Iterator<Map.Entry<UUID, SkillRun>> it = runs.entrySet().iterator(); it.hasNext(); ) {
            SkillRun r = it.next().getValue();
            if (r.tick()) it.remove();
        }
        queue.tick(plugin.settings().maxBlocksPerTick());
    }

    /** Tắt plugin: kết thúc mọi kỹ năng, và (tuỳ cấu hình) khôi phục ngay lập tức mọi block. */
    public void shutdown() {
        if (task != null) task.cancel();
        for (SkillRun r : new ArrayList<>(runs.values())) r.end(true);
        runs.clear();
        queue.flush();                                              // áp dụng nốt mọi job đang chờ
        if (plugin.settings().restoreOnDisable()) plugin.history().restoreEverything();
    }
}
