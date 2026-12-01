package dev.godwand.core;

import dev.godwand.GodWandPlugin;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.TileState;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Mọi thay đổi địa hình của một kỹ năng đi qua đây:
 *  - kiểm tra an toàn (blacklist, bedrock, tile entity, vùng bảo vệ, chunk đã nạp),
 *  - xếp hàng theo tick (BlockQueue, giới hạn max-blocks-per-tick),
 *  - lưu snapshot BlockData gốc để khôi phục theo batch.
 * visualOnly = true: không đụng block thật (chỉ gọi callback để dựng hiệu ứng).
 */
public final class TerrainEditor {

    public record Removed(Block block, BlockData data) {}

    private final GodWandPlugin plugin;
    private final BlockQueue queue;
    private final World world;
    private final Protection protection;
    private final boolean visualOnly;
    private final Map<Long, BlockData> originals = new LinkedHashMap<>();

    /** Khoá toàn cục: block đang bị MỘT kỹ năng thay đổi thì kỹ năng khác không được đụng (tránh snapshot sai). */
    private static final Map<UUID, Set<Long>> LOCKED = new HashMap<>();
    private Set<Long> locked() { return LOCKED.computeIfAbsent(world.getUID(), k -> new HashSet<>()); }
    public static int lockedTotal() { int n = 0; for (Set<Long> s : LOCKED.values()) n += s.size(); return n; }
    private void record(Block b) {
        long k = b.getBlockKey();
        if (originals.putIfAbsent(k, b.getBlockData()) == null) locked().add(k);
    }
    private void unlock(long k) { locked().remove(k); }

    public TerrainEditor(GodWandPlugin plugin, Player owner, boolean visualOnly) {
        this.plugin = plugin;
        this.queue = plugin.skills().queue();
        this.world = owner.getWorld();
        this.protection = new Protection(owner, plugin.settings().protectionMode());
        this.visualOnly = visualOnly;
    }

    public int snapshotSize() { return originals.size(); }

    public boolean canEdit(Block b) {
        Material m = b.getType();
        if (m.isAir() || b.isLiquid()) return false;
        if (locked().contains(b.getBlockKey())) return false;
        if (m.getHardness() < 0) return false;
        if (plugin.settings().blacklist().contains(m)) return false;
        if (!world.isChunkLoaded(b.getX() >> 4, b.getZ() >> 4)) return false;
        if (b.getState(false) instanceof TileState) return false;
        return protection.allowed(b);
    }

    private boolean canPlaceAt(Block b) {
        Material m = b.getType();
        if (locked().contains(b.getBlockKey())) return false;
        if (m.getHardness() < 0 || plugin.settings().blacklist().contains(m)) return false;
        if (!world.isChunkLoaded(b.getX() >> 4, b.getZ() >> 4)) return false;
        if (b.getState(false) instanceof TileState) return false;
        return protection.allowed(b);
    }

    /** Xoá các block (theo đúng thứ tự danh sách), gọi cb với dữ liệu gốc. */
    public void carve(Collection<Block> blocks, Consumer<Removed> cb) {
        final List<Block> list = new ArrayList<>(blocks);
        final int[] i = {0};
        queue.submit(budget -> {
            while (i[0] < list.size()) {
                Block b = list.get(i[0]);
                if (!canEdit(b)) { i[0]++; continue; }
                if (!budget.take()) return false;
                i[0]++;
                BlockData data = b.getBlockData();
                if (!visualOnly) {
                    record(b);
                    b.setBlockData(AIR, false);
                    clearDependent(b);
                }
                if (cb != null) cb.accept(new Removed(b, data));
            }
            return true;
        });
    }

    /** Đặt block mới (vd cầu, vòng xoáy nham thạch). */
    public void place(Collection<Block> blocks, Function<Block, BlockData> mapper) {
        if (visualOnly) return;
        final List<Block> list = new ArrayList<>(blocks);
        final int[] i = {0};
        queue.submit(budget -> {
            while (i[0] < list.size()) {
                Block b = list.get(i[0]);
                if (!canPlaceAt(b)) { i[0]++; continue; }
                if (!budget.take()) return false;
                i[0]++;
                BlockData nd = mapper.apply(b);
                if (nd == null) continue;
                record(b);
                b.setBlockData(nd, false);
            }
            return true;
        });
    }

    /** Khôi phục một nhóm block cụ thể (bỏ qua key chưa từng bị đổi). */
    public void restoreKeys(Collection<Long> keys, Consumer<Block> cb) {
        final List<Long> list = new ArrayList<>();
        final List<BlockData> datas = new ArrayList<>();
        for (Long k : keys) {
            BlockData d = originals.remove(k);
            if (d != null) { list.add(k); datas.add(d); unlock(k); }
        }
        submitRestore(list, datas, cb);
    }

    /** Khôi phục toàn bộ snapshot, từ thấp lên cao (đất trước, cây/cỏ sau). */
    public void restoreAll(Consumer<Block> cb) {
        List<Map.Entry<Long, BlockData>> entries = new ArrayList<>(originals.entrySet());
        originals.clear();
        entries.sort(Comparator.comparingInt(e -> world.getBlockAtKey(e.getKey()).getY()));
        List<Long> keys = new ArrayList<>(entries.size());
        List<BlockData> datas = new ArrayList<>(entries.size());
        for (var e : entries) { keys.add(e.getKey()); datas.add(e.getValue()); unlock(e.getKey()); }
        submitRestore(keys, datas, cb);
    }

    /** Bỏ snapshot (khi restore-terrain = false). */
    public void forget() { for (Long k : originals.keySet()) unlock(k); originals.clear(); }

    /** Xoá cỏ/hoa/đuốc... ngay phía trên block vừa bị xoá để không bị lơ lửng. */
    private void clearDependent(Block b) {
        Block up = b.getRelative(0, 1, 0);
        Material m = up.getType();
        if (m.isAir() || up.isLiquid() || m.isSolid() || m.getHardness() > 0 || locked().contains(up.getBlockKey())) return;
        if (plugin.settings().blacklist().contains(m) || up.getState(false) instanceof TileState) return;
        record(up);
        up.setBlockData(AIR, false);
    }

    private void submitRestore(List<Long> keys, List<BlockData> datas, Consumer<Block> cb) {
        if (keys.isEmpty()) return;
        final int[] i = {0};
        queue.submit(budget -> {
            while (i[0] < keys.size()) {
                if (!budget.take()) return false;
                Block b = world.getBlockAtKey(keys.get(i[0]));
                if (world.isChunkLoaded(b.getX() >> 4, b.getZ() >> 4)) {
                    b.setBlockData(datas.get(i[0]), false);
                    if (cb != null) cb.accept(b);
                }
                i[0]++;
            }
            return true;
        });
    }

    private static final BlockData AIR = org.bukkit.Bukkit.createBlockData(Material.AIR);
}
