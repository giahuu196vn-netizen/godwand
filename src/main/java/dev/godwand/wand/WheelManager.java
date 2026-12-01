package dev.godwand.wand;

import dev.godwand.GodWandPlugin;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

import java.time.Duration;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/**
 * Vòng chọn kỹ năng (radial wheel).
 * - Có resource pack: tiêu đề = glyph bánh xe (font godwand:wheel), ô đang chọn được tô sáng.
 * - Không có pack: actionbar dạng danh sách.
 * Chọn bằng: xoay camera (look-select) hoặc cuộn chuột; F / chuột phải xác nhận; chuột trái huỷ.
 */
public final class WheelManager {

    public static final Key FONT = Key.key("godwand", "wheel");
    private static final SkillId[] SKILLS = SkillId.values();

    private static final class State { int index; float yaw0, pitch0; int lastRendered = -1; int sinceRender; }

    private final GodWandPlugin plugin;
    private final Map<UUID, State> open = new HashMap<>();
    private BukkitTask task;

    public WheelManager(GodWandPlugin plugin) { this.plugin = plugin; }

    public void start() { task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 2L, 2L); }

    public boolean isOpen(Player p) { return open.containsKey(p.getUniqueId()); }

    public void open(Player p) {
        State s = new State();
        s.index = plugin.wand().skill(p).ordinal();
        s.yaw0 = p.getLocation().getYaw();
        s.pitch0 = p.getLocation().getPitch();
        open.put(p.getUniqueId(), s);
        p.playSound(p.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_RESONATE, 0.7f, 1.4f);
        render(p, s);
    }

    public void scroll(Player p, int delta) {
        State s = open.get(p.getUniqueId());
        if (s == null) return;
        s.index = Math.floorMod(s.index + delta, SKILLS.length);
        s.yaw0 = p.getLocation().getYaw();
        s.pitch0 = p.getLocation().getPitch();
        p.playSound(p.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.6f, 1.2f);
        render(p, s);
    }

    /** Dùng khi Shift+chuột phải (không mở vòng): chuyển nhanh sang kỹ năng kế. */
    public void quickCycle(Player p, int delta) {
        SkillId next = SKILLS[Math.floorMod(plugin.wand().skill(p).ordinal() + delta, SKILLS.length)];
        plugin.wand().setSkill(p, next);
        p.sendActionBar(Component.text("» ", NamedTextColor.DARK_GRAY).append(Component.text(next.display(), next.color())));
        p.playSound(p.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.6f, 1.1f);
    }

    public void confirm(Player p) {
        State s = open.remove(p.getUniqueId());
        if (s == null) return;
        SkillId id = SKILLS[s.index];
        plugin.wand().setSkill(p, id);
        p.clearTitle();
        p.sendActionBar(Component.text("Đã chọn: ", NamedTextColor.GRAY).append(Component.text(id.display(), id.color())));
        p.playSound(p.getLocation(), Sound.BLOCK_BEACON_ACTIVATE, 0.5f, 1.8f);
    }

    public void cancel(Player p) {
        if (open.remove(p.getUniqueId()) != null) p.clearTitle();
    }

    public void closeAll() {
        for (UUID id : open.keySet()) {
            Player p = Bukkit.getPlayer(id);
            if (p != null) p.clearTitle();
        }
        open.clear();
        if (task != null) task.cancel();
    }

    private void tick() {
        Iterator<Map.Entry<UUID, State>> it = open.entrySet().iterator();
        while (it.hasNext()) {
            var e = it.next();
            Player p = Bukkit.getPlayer(e.getKey());
            if (p == null || !p.isOnline() || !plugin.wand().isWand(p.getInventory().getItemInMainHand())) {
                if (p != null) p.clearTitle();
                it.remove();
                continue;
            }
            State s = e.getValue();
            if (plugin.settings().lookSelect()) {
                float dyaw = wrap(p.getLocation().getYaw() - s.yaw0);
                float dpitch = p.getLocation().getPitch() - s.pitch0;
                double mag = Math.hypot(dyaw, dpitch);
                if (mag > plugin.settings().deadzone()) {
                    double ang = Math.atan2(dyaw, -dpitch); // 0 = lên trên, dương = theo chiều kim đồng hồ
                    double seg = Math.PI * 2 / SKILLS.length;
                    int idx = Math.floorMod((int) Math.round(ang / seg), SKILLS.length);
                    if (idx != s.index) {
                        s.index = idx;
                        p.playSound(p.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.4f, 1.0f + idx * 0.1f);
                    }
                }
            }
            s.sinceRender += 2;
            if (s.lastRendered != s.index || s.sinceRender >= 8) render(p, s);
        }
    }

    private void render(Player p, State s) {
        s.lastRendered = s.index;
        s.sinceRender = 0;
        SkillId id = SKILLS[s.index];
        if (plugin.settings().glyphWheel()) {
            char glyph = (char) (plugin.settings().glyphBase() + s.index);
            Component main = Component.text(String.valueOf(glyph)).font(FONT).color(NamedTextColor.WHITE);
            Component sub = Component.text(id.display(), id.color()).decorate(TextDecoration.BOLD);
            p.showTitle(Title.title(main, sub, Title.Times.times(Duration.ZERO, Duration.ofMillis(650), Duration.ZERO)));
            p.sendActionBar(Component.text(id.description(), NamedTextColor.GRAY));
        } else {
            Component bar = Component.empty();
            for (SkillId k : SKILLS) {
                boolean sel = k == id;
                bar = bar.append(Component.text(sel ? " [" + k.display() + "] " : " " + k.display() + " ",
                        sel ? k.color() : NamedTextColor.DARK_GRAY, sel ? TextDecoration.BOLD : TextDecoration.ITALIC));
            }
            p.sendActionBar(bar);
        }
    }

    private static float wrap(float a) {
        a %= 360f;
        if (a > 180f) a -= 360f;
        if (a < -180f) a += 360f;
        return a;
    }
}
