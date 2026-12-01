package dev.godwand.core;

import dev.godwand.GodWandPlugin;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.TileState;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Player;

import java.util.*;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Mọi thay đổi địa hình của một kỹ năng đi qua đây:
 *  - kiểm tra an toàn (blacklist, bedrock, tile entity, vùng bảo vệ, chunk đã nạp, khoá toàn cục),
 *  - xếp hàng theo tick (BlockQueue, giới hạn max-blocks-per-tick),
 *  - lưu snapshot (Saved) để khôi phục: tự động (auto-restore) hoặc chuyển vào TerrainHistory để chiêu Restoration xử lý.
 * visualOnly = true: không đụng block thật (chỉ gọi callback để dựng hiệu ứng).
 */
public final class TerrainEditor {

    public record Removed(Block block, BlockData data) {}
    public record Saved(int x, int y, int z, BlockData data) {}

    private static final BlockData AIR = Bukkit.createBlockData(Material.AIR);
    /** Khoá toàn cục: block đang bị thay đổi (chưa được khôi phục) thì kỹ năng khác không được đụng. */
    private static final Map<UUID, Set<Long>> LOCKED = new HashMap<>();

    private final GodWandPlugin plugin;
    private final BlockQueue queue;
    private final World world;
    private final Protection protection;
    private final boolean visualOnly;
    private final Map<Long, Saved> originals = new LinkedHashMap<>();

    public TerrainEditor(GodWandPlugin plugin, Player owner, boolean visualOnly) {
        this.plugin = plugin;
        this.queue = plugin.skills().queue();
        this.world = owner.getWorld();
        this.protection = new Protection(owner, plugin.settings().protectionMode());
        this.visualOnly = visualOnly;
    }

    private static Set<Long> lockedSet(UUID w) { return LOCKED.computeIfAbsent(w, k -> new HashSet<>()); }
    public static void unlock(UUID world, long key) { Set<Long> s = LOCKED.get(world); if (s != null) s.remove(key); }
    public static int lockedTotal() { int n = 0; for (Set<Long> s : LOCKED.values()) n += s.size(); return n; }

    private void record(Block b) {
        long k = b.getBlockKey();
        if (originals.containsKey(k)) return;
        originals.put(k, new Saved(b.getX(), b.getY(), b.getZ(), b.getBlockData()));
        lockedSet(world.getUID()).add(k);
    }

    public int snapshotSize() { return originals.size(); }

    public boolean canEdit(Block b) {
        Material m = b.getType();
        if (m.isAir() || b.isLiquid()) return false;
        if (lockedSet(world.getUID()).contains(b.getBlockKey())) return false;
        if (m.getHardness() < 0) return false;
        if (plugin.settings().blacklist().contains(m)) return false;
        if (!world.isChunkLoaded(b.getX() >> 4, b.getZ() >> 4)) return false;
        if (b.getState(false) instanceof TileState) return false;
        return protection.allowed(b);
    }

    private boolean canPlaceAt(Block b) {
        Material m = b.getType();
        if (lockedSet(world.getUID()).contains(b.getBlockKey())) return false;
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

    /** Xoá cỏ/hoa/đuốc... ngay phía trên block vừa bị xoá để không lơ lửng. */
    private void clearDependent(Block b) {
        Block up = b.getRelative(0, 1, 0);
        Material m = up.getType();
        if (m.isAir() || up.isLiquid() || m.isSolid() || m.getHardness() > 0
                || lockedSet(world.getUID()).contains(up.getBlockKey())) return;
        if (plugin.settings().blacklist().contains(m) || up.getState(false) instanceof TileState) return;
        record(up);
        up.setBlockData(AIR, false);
    }

    /** Khôi phục một nhóm block cụ thể (bỏ qua key chưa từng bị đổi). */
    public void restoreKeys(Collection<Long> keys, Consumer<Block> cb) {
        List<Saved> list = new ArrayList<>();
        for (Long k : keys) {
            Saved s = originals.remove(k);
            if (s != null) { list.add(s); unlock(world.getUID(), k); }
        }
        submitRestore(list, cb);
    }

    /** Khôi phục toàn bộ snapshot, từ thấp lên cao. */
    public void restoreAll(Consumer<Block> cb) {
        List<Saved> list = new ArrayList<>(originals.values());
        for (Long k : originals.keySet()) unlock(world.getUID(), k);
        originals.clear();
        list.sort(Comparator.comparingInt(Saved::y));
        submitRestore(list, cb);
    }

    /** Lấy toàn bộ snapshot ra (để chuyển vào TerrainHistory). Khoá được GIỮ nguyên. */
    public Map<Long, Saved> drain() {
        Map<Long, Saved> copy = new LinkedHashMap<>(originals);
        originals.clear();
        return copy;
    }

    /** Bỏ snapshot, chấp nhận thay đổi vĩnh viễn. */
    public void forget() {
        for (Long k : originals.keySet()) unlock(world.getUID(), k);
        originals.clear();
    }

    private void submitRestore(List<Saved> list, Consumer<Block> cb) {
        if (list.isEmpty()) return;
        final int[] i = {0};
        queue.submit(budget -> {
            while (i[0] < list.size()) {
                if (!budget.take()) return false;
                Saved s = list.get(i[0]++);
                if (!world.isChunkLoaded(s.x() >> 4, s.z() >> 4)) continue;
                Block b = world.getBlockAt(s.x(), s.y(), s.z());
                b.setBlockData(s.data(), false);
                if (cb != null) cb.accept(b);
            }
            return true;
        });
    }
}
