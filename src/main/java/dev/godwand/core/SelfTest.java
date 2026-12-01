package dev.godwand.core;

import dev.godwand.GodWandPlugin;
import dev.godwand.skill.SkillRun;
import dev.godwand.wand.SkillId;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Display;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.List;

/**
 * Tự kiểm tra ổn định: chạy lần lượt từng kỹ năng quanh người chơi rồi báo cáo
 *  - thời gian (tick), mspt trung bình / lớn nhất trong lúc chạy,
 *  - số Display bị rò rỉ sau khi kết thúc (phải = 0),
 *  - số block địa hình còn khác trước khi chạy (phải = 0 khi restore-terrain bật),
 *  - hàng đợi block đã xả hết chưa, số block đang bị khoá.
 * CHÚ Ý: phá địa hình thật quanh người chơi (rồi khôi phục) -> chạy trong world thử nghiệm/arena.
 */
public final class SelfTest {
    private static final int RADIUS = 56, HALF_Y = 28, STEP = 2, TIMEOUT = 5000;

    private final GodWandPlugin plugin;
    private final Player player;
    private final World world;
    private final Location origin;
    private final List<SkillId> queue = new ArrayList<>(List.of(SkillId.values()));
    private boolean restoring;
    private final List<Component> report = new ArrayList<>();
    private BukkitTask task;
    private SkillId current;
    private short[] before;
    private int t, settle;
    private double sumMspt, maxMspt;
    private int samples;
    private boolean started;

    public SelfTest(GodWandPlugin plugin, Player player) {
        this.plugin = plugin;
        this.player = player;
        this.world = player.getWorld();
        this.origin = player.getLocation().clone();
    }

    public void start() {
        say("Bắt đầu selftest " + queue.size() + " kỹ năng. Đứng yên ở nơi thoáng (arena), đừng dùng gậy. Có thể mất 1-3 phút.", NamedTextColor.YELLOW);
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 20L, 1L);
    }

    private void tick() {
        if (!player.isOnline() || !player.getWorld().equals(world)) { finish("Người chơi rời world - dừng."); return; }
        if (current == null) {
            if (queue.isEmpty()) { finish(null); return; }
            current = queue.remove(0);
            if (current == SkillId.TERRA_RESTORE) { current = null; return; }   // được kiểm tra gián tiếp sau mỗi kỹ năng
            restoring = false;
            player.teleport(origin);
            before = sample();
            String err = plugin.skills().cast(player, current);
            if (err != null) { add(current, false, "không chạy được: " + err); current = null; return; }
            t = 0; settle = 0; sumMspt = maxMspt = 0; samples = 0; started = true;
            return;
        }
        t++;
        double mspt = Bukkit.getAverageTickTime();
        sumMspt += mspt; samples++; maxMspt = Math.max(maxMspt, mspt);

        SkillRun run = plugin.skills().get(player);
        if (run != null) {
            if (current == SkillId.SPATIAL_PATH) {
                if (t < 100) player.teleport(player.getLocation().add(player.getLocation().getDirection().setY(0).normalize().multiply(0.45)));
                else if (t == 100) run.stop();
            } else if (run.id() != SkillId.TERRA_RESTORE && run.acceptsInput() && run.age() >= (current == SkillId.STONE_CANNON ? 110 : 60)) {
                run.onUse();
            }
        }
        if (t > TIMEOUT) { plugin.skills().cancel(player); add(current, false, "QUÁ THỜI GIAN (>" + TIMEOUT + " tick)"); next(); return; }
        if (run == null && plugin.skills().queue().pending() == 0) {
            if (++settle < 10) return;       // chờ vài tick cho entity bị xoá hẳn
            if (!restoring && plugin.history().size(player.getUniqueId(), world) > 0
                    && !plugin.getConfig().getBoolean(current.configPath() + ".auto-restore", false)) {
                // chạy chiêu Restoration để kiểm tra khôi phục
                player.teleport(origin);
                String err = plugin.skills().cast(player, SkillId.TERRA_RESTORE);
                restoring = true; settle = 0;
                if (err != null) { add(current, false, "không chạy được Restoration: " + err); next(); }
                return;
            }
            verify();
            next();
        }
    }

    private void verify() {
        boolean restore = plugin.getConfig().getBoolean(current.configPath() + ".terrain-damage", true);
        short[] after = sample();
        int diff = 0;
        for (int i = 0; i < after.length; i++) if (after[i] != before[i]) diff++;
        int leaked = 0;
        for (Display d : world.getEntitiesByClass(Display.class)) if (d.getScoreboardTags().contains(Fx.TAG)) leaked++;
        double avg = samples == 0 ? 0 : sumMspt / samples;
        boolean ok = leaked == 0 && (!restore || diff == 0) && Scope.total() == 0;
        add(current, ok, String.format("%d tick | mspt tb %.1f / max %.1f | display rò rỉ %d | khác biệt block %d%s | scope %d | khoá %d",
                t, avg, maxMspt, leaked, diff, restore ? "" : " (restore tắt)", Scope.total(), TerrainEditor.lockedTotal()));
    }

    private void next() { current = null; }

    /** Mẫu loại block (mỗi STEP block theo x/z) quanh điểm xuất phát. */
    private short[] sample() {
        int cx = origin.getBlockX(), cy = origin.getBlockY(), cz = origin.getBlockZ();
        int n = (2 * RADIUS / STEP + 1);
        short[] out = new short[n * n * (2 * HALF_Y + 1)];
        int i = 0;
        for (int x = -RADIUS; x <= RADIUS; x += STEP)
            for (int z = -RADIUS; z <= RADIUS; z += STEP) {
                boolean loaded = world.isChunkLoaded((cx + x) >> 4, (cz + z) >> 4);
                for (int y = -HALF_Y; y <= HALF_Y; y++) {
                    int by = cy + y;
                    out[i++] = (!loaded || by < world.getMinHeight() || by >= world.getMaxHeight()) ? -1
                            : (short) world.getBlockAt(cx + x, by, cz + z).getType().ordinal();
                }
            }
        return out;
    }

    private void add(SkillId id, boolean ok, String msg) {
        Component line = Component.text((ok ? "[OK] " : "[LỖI] "), ok ? NamedTextColor.GREEN : NamedTextColor.RED)
                .append(Component.text(id.display() + ": ", NamedTextColor.WHITE)).append(Component.text(msg, NamedTextColor.GRAY));
        report.add(line);
        player.sendMessage(line);
    }

    private void finish(String abort) {
        if (task != null) task.cancel();
        if (abort != null) say(abort, NamedTextColor.RED);
        plugin.skills().cancel(player);
        say("Selftest xong. Block đang khoá: " + TerrainEditor.lockedTotal() + ", display còn lại: " + Scope.total()
                + ", hàng đợi: " + plugin.skills().queue().pending(), NamedTextColor.YELLOW);
    }

    private void say(String s, NamedTextColor c) { player.sendMessage(Component.text("[GodWand] " + s, c)); }
}
