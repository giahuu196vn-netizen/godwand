package dev.godwand.core;

import dev.godwand.GodWandPlugin;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;

import java.util.*;
import java.util.function.Consumer;

/**
 * Lịch sử địa hình bị thay đổi theo từng người chơi. Các kỹ năng phá hoại KHÔNG tự khôi phục:
 * snapshot được chuyển vào đây và chỉ được dựng lại khi người chơi dùng chiêu Restoration (hoặc /godwand restore).
 * Block trong lịch sử vẫn bị khoá để kỹ năng khác không snapshot sai.
 */
public final class TerrainHistory {

    public record Entry(long key, TerrainEditor.Saved saved, double dist) {}

    private final GodWandPlugin plugin;
    private final Map<UUID, Map<UUID, LinkedHashMap<Long, TerrainEditor.Saved>>> data = new HashMap<>();

    public TerrainHistory(GodWandPlugin plugin) { this.plugin = plugin; }

    public void absorb(UUID player, World w, Map<Long, TerrainEditor.Saved> originals) {
        if (originals.isEmpty()) return;
        LinkedHashMap<Long, TerrainEditor.Saved> m = data.computeIfAbsent(player, k -> new HashMap<>())
                .computeIfAbsent(w.getUID(), k -> new LinkedHashMap<>());
        for (var e : originals.entrySet()) m.putIfAbsent(e.getKey(), e.getValue());
        int max = plugin.settings().historyMax();
        if (m.size() > max) {
            Iterator<Map.Entry<Long, TerrainEditor.Saved>> it = m.entrySet().iterator();
            int drop = m.size() - max;
            while (drop-- > 0 && it.hasNext()) {          // quá giới hạn: thay đổi cũ nhất trở thành vĩnh viễn
                TerrainEditor.unlock(w.getUID(), it.next().getKey());
                it.remove();
            }
        }
    }

    public int size(UUID player) {
        int n = 0;
        var worlds = data.get(player);
        if (worlds != null) for (var m : worlds.values()) n += m.size();
        return n;
    }

    public int size(UUID player, World w) {
        var worlds = data.get(player);
        LinkedHashMap<Long, TerrainEditor.Saved> m = worlds == null ? null : worlds.get(w.getUID());
        return m == null ? 0 : m.size();
    }

    /** Lấy ra (xoá khỏi lịch sử) các block trong bán kính, sắp xếp gần -> xa. */
    public List<Entry> take(UUID player, World w, Location c, double radius) {
        var worlds = data.get(player);
        LinkedHashMap<Long, TerrainEditor.Saved> m = worlds == null ? null : worlds.get(w.getUID());
        List<Entry> out = new ArrayList<>();
        if (m == null) return out;
        double r2 = radius * radius;
        for (Iterator<Map.Entry<Long, TerrainEditor.Saved>> it = m.entrySet().iterator(); it.hasNext(); ) {
            var e = it.next();
            TerrainEditor.Saved s = e.getValue();
            double dx = s.x() + .5 - c.getX(), dy = s.y() + .5 - c.getY(), dz = s.z() + .5 - c.getZ();
            double d2 = dx * dx + dy * dy + dz * dz;
            if (d2 <= r2) { out.add(new Entry(e.getKey(), s, Math.sqrt(d2))); it.remove(); }
        }
        out.sort(Comparator.comparingDouble(Entry::dist));
        return out;
    }

    /** Dựng lại các block theo hàng đợi (giới hạn max-blocks-per-tick). Chunk chưa nạp -> trả lại lịch sử. */
    public void restore(World w, UUID player, List<Entry> list, Consumer<Block> cb) {
        if (list.isEmpty()) return;
        final int[] i = {0};
        plugin.skills().queue().submit(budget -> {
            while (i[0] < list.size()) {
                if (!budget.take()) return false;
                Entry e = list.get(i[0]++);
                TerrainEditor.Saved s = e.saved();
                if (!w.isChunkLoaded(s.x() >> 4, s.z() >> 4)) {
                    data.computeIfAbsent(player, k -> new HashMap<>()).computeIfAbsent(w.getUID(), k -> new LinkedHashMap<>())
                            .putIfAbsent(e.key(), s);
                    continue;
                }
                Block b = w.getBlockAt(s.x(), s.y(), s.z());
                b.setBlockData(s.data(), false);
                TerrainEditor.unlock(w.getUID(), e.key());
                if (cb != null) cb.accept(b);
            }
            return true;
        });
    }

    /** Khôi phục NGAY (đồng bộ, không giới hạn) - dùng khi tắt plugin. */
    public void restoreEverything() {
        for (var pe : data.entrySet()) {
            for (var we : pe.getValue().entrySet()) {
                World w = Bukkit.getWorld(we.getKey());
                if (w == null) continue;
                List<TerrainEditor.Saved> list = new ArrayList<>(we.getValue().values());
                list.sort(Comparator.comparingInt(TerrainEditor.Saved::y));
                for (TerrainEditor.Saved s : list) w.getBlockAt(s.x(), s.y(), s.z()).setBlockData(s.data(), false);
                for (Long k : we.getValue().keySet()) TerrainEditor.unlock(we.getKey(), k);
            }
        }
        data.clear();
    }

    /** Dành cho lệnh /godwand restore: khôi phục mọi thứ của một người trong world hiện tại. */
    public int restoreAllQueued(UUID player, World w) {
        List<Entry> list = take(player, w, new Location(w, 0, 0, 0), Double.MAX_VALUE / 4);
        list.sort(Comparator.comparingInt(e -> e.saved().y()));
        restore(w, player, list, null);
        return list.size();
    }
}
