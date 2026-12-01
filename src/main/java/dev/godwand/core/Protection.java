package dev.godwand.core;

import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.block.BlockBreakEvent;

import java.util.HashMap;
import java.util.Map;

/**
 * Kiểm tra vùng bảo vệ bằng cách "hỏi" các plugin khác qua BlockBreakEvent giả (không drop, không exp).
 * Chế độ chunk: hỏi 1 lần mỗi chunk rồi cache (nhanh). Chế độ block: hỏi từng block (chậm).
 */
public final class Protection {
    private final Player player;
    private final String mode;
    private final boolean bypass;
    private final Map<Long, Boolean> chunkCache = new HashMap<>();

    public Protection(Player player, String mode) {
        this.player = player;
        this.mode = mode;
        this.bypass = mode.equals("off") || player.hasPermission("godwand.bypass.protection");
    }

    public boolean allowed(Block b) {
        if (bypass) return true;
        if (mode.equals("block")) return ask(b);
        long ck = (((long) (b.getX() >> 4)) << 32) ^ (b.getZ() >> 4 & 0xFFFFFFFFL);
        Boolean cached = chunkCache.get(ck);
        if (cached == null) {
            cached = ask(b);
            chunkCache.put(ck, cached);
        }
        return cached;
    }

    private boolean ask(Block b) {
        BlockBreakEvent e = new BlockBreakEvent(b, player);
        e.setDropItems(false);
        e.setExpToDrop(0);
        b.getWorld().getServer().getPluginManager().callEvent(e);
        return !e.isCancelled();
    }
}
