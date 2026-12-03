package dev.godwand.skill;

import dev.godwand.GodWandPlugin;
import dev.godwand.core.Scope;
import dev.godwand.core.Shockwave;
import dev.godwand.core.Swarm;
import dev.godwand.core.TerrainEditor;
import dev.godwand.wand.SkillId;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

import java.util.*;

/**
 * Một lần dùng kỹ năng. Vòng đời: constructor -> tick() mỗi tick đến khi onTick() trả true -> end().
 * end() luôn được gọi đúng 1 lần (kể cả khi người chơi thoát/chết/đổi world/plugin tắt) và dọn mọi Display.
 */
public abstract sealed class SkillRun
        permits AtomicRun, StoneCannonRun, RestoreRun, SwordRainRun, BlockWingsRun, HollowPurpleRun,
                BabylonRun, SwordPillarsRun, ShadowDomainRun, FugaRun, BlockThrowRun, HeavenlyRun,
                ChronoStasisRun, ThirteenthHourRun {

    protected final GodWandPlugin plugin;
    protected final Player player;
    protected final World world;
    protected final SkillId skill;
    protected final ConfigurationSection cfg;
    protected final Scope scope;
    protected final Swarm swarm;
    protected final TerrainEditor terrain;
    protected int age;
    private boolean ended;
    private final List<Shockwave> waves = new ArrayList<>();
    private final Set<UUID> darkened = new HashSet<>();

    protected SkillRun(GodWandPlugin plugin, Player player, SkillId skill) {
        this.plugin = plugin;
        this.player = player;
        this.world = player.getWorld();
        this.skill = skill;
        ConfigurationSection s = plugin.getConfig().getConfigurationSection(skill.configPath());
        this.cfg = s != null ? s : plugin.getConfig().createSection(skill.configPath());
        this.scope = new Scope(plugin.settings().maxDisplaysPerRun(), plugin.settings().maxDisplaysTotal());
        this.swarm = new Swarm(world, scope);
        this.terrain = new TerrainEditor(plugin, player, !(cfg.getBoolean("terrain-damage", true) && plugin.getConfig().getBoolean("settings.allow-block-damage", true)));
    }

    public final SkillId id() { return skill; }
    public final int age() { return age; }

    /** Sóng xung kích nở ra từ c (tự quản lý vòng đời). */
    protected void wave(Location c, double maxR, int life, float width, Material mat) {
        waves.add(new Shockwave(scope, c, maxR, life, width, Bukkit.createBlockData(mat), 32));
    }

    /** @return true khi kỹ năng đã hoàn tất. */
    protected abstract boolean onTick();

    protected void onEnd(boolean cancelled) { }

    /** Kỹ năng đang chờ người chơi bấm chuột phải thêm lần nữa (thả sạc, nổ sớm...). */
    public boolean acceptsInput() { return false; }
    public void onUse() { }
    /** Bật/tắt bằng chuột phải (Block Wings). */
    public boolean toggles() { return false; }
    /** Chuột trái khi acceptsInput(): trả true nếu kỹ năng tự xử lý (không bị huỷ). */
    public boolean onLeft() { return false; }
    /** Người chơi yêu cầu dừng (chuột trái / chuột phải với skill toggle). */
    public void stop() { end(true); }

    public final boolean tick() {
        if (ended) return true;
        if (!player.isOnline() || player.isDead() || !player.getWorld().equals(world)) {
            end(true);
            return true;
        }
        age++;
        try {
            if (onTick()) { end(false); return true; }
            swarm.tick();
            waves.removeIf(w -> { boolean done = w.tick(); if (done) w.remove(); return done; });
        } catch (Throwable t) {
            plugin.getLogger().log(java.util.logging.Level.SEVERE, "Lỗi kỹ năng " + skill.key(), t);
            end(true);
            return true;
        }
        return false;
    }

    public final void end(boolean cancelled) {
        if (ended) return;
        ended = true;
        try { onEnd(cancelled); }
        catch (Throwable t) { plugin.getLogger().log(java.util.logging.Level.SEVERE, "Lỗi onEnd " + skill.key(), t); }
        for (UUID id : darkened) {
            Player p = Bukkit.getPlayer(id);
            if (p != null) p.resetPlayerTime();
        }
        swarm.clear();
        scope.clear();
    }

    // ---------------- cấu hình ----------------
    protected double d(String k, double def) { return cfg.getDouble(k, def); }
    protected int i(String k, int def) { return cfg.getInt(k, def); }
    protected boolean b(String k, boolean def) { return cfg.getBoolean(k, def); }

    /** Sau khi kết thúc: khôi phục hoặc quên snapshot theo cấu hình. */
    protected void finishTerrain(java.util.function.Consumer<Block> fx) {
        if (b("auto-restore", false) || restoreSeconds() > 0) terrain.restoreAll(fx);                           // tự khôi phục (tuỳ chọn)
        else plugin.history().absorb(player.getUniqueId(), world, terrain.drain());     // mặc định: chờ chiêu Restoration
    }

    /** Số tick chờ trước khi kết thúc: chỉ chờ khi bật auto-restore. */
    protected int restoreWait(int delay) {
        if (restoreSeconds() > 0) return restoreSeconds() * 20;
        return b("auto-restore", false) ? delay : 0;
    }

    /** settings.restore-terrain-after-seconds (0 = chỉ khôi phục bằng chiêu Restoration). */
    protected int restoreSeconds() { return plugin.getConfig().getInt("settings.restore-terrain-after-seconds", 0); }

    /** Hệ số giảm tải khi bật settings.performance-mode (0.5) hoặc 1.0. */
    protected double perf() { return plugin.getConfig().getBoolean("settings.performance-mode", false) ? 0.5 : 1.0; }
    protected int pc(int n) { return Math.max(1, (int) Math.round(n * perf())); }
    /** Cho phép hiệu ứng chớp/đổi màu toàn màn hình? (tắt bằng settings.screen-flash hoặc performance-mode). */
    protected boolean flashOk() { return plugin.getConfig().getBoolean("settings.screen-flash", true) && perf() >= 1.0; }


    protected void screenFlash(Location c, double r, int rgb, int level, int stay) {
        if (!flashOk()) return;
        for (Player p : playersNear(c, r)) plugin.packetFx().tint(p, net.kyori.adventure.text.format.TextColor.color(rgb), level, 0, stay, stay * 2);
    }

    protected double dm(double v) { return v * plugin.settings().damageMultiplier(); }

    /** Nếu thực thể đang kẹt trong block rắn -> dịch lên chỗ trống gần nhất phía trên. */
    protected void unbury(org.bukkit.entity.LivingEntity e) {
        Block eye = e.getEyeLocation().getBlock();
        if (eye.isPassable() || !eye.getType().isSolid()) return;
        Location l = e.getLocation();
        int x = l.getBlockX(), y = l.getBlockY(), z = l.getBlockZ();
        for (int dy = 0; dy < 120; dy++) {
            Block a = world.getBlockAt(x, y + dy, z);
            if (a.isPassable() && !a.isLiquid() && a.getRelative(0, 1, 0).isPassable()) {
                e.teleport(new Location(world, x + .5, y + dy, z + .5, l.getYaw(), l.getPitch()));
                e.setFallDistance(0);
                return;
            }
        }
    }

    // ---------------- tiện ích ----------------
    protected Location target(double range) {
        Location eye = player.getEyeLocation();
        RayTraceResult r = world.rayTraceBlocks(eye, eye.getDirection(), range, FluidCollisionMode.NEVER, true);
        if (r != null) return r.getHitPosition().toLocation(world);
        Location end = eye.clone().add(eye.getDirection().multiply(range));
        end.setY(groundY(end.getBlockX(), end.getBlockZ()) + 1);
        return end;
    }

    protected int groundY(int x, int z) {
        return world.getHighestBlockYAt(x, z, HeightMap.MOTION_BLOCKING_NO_LEAVES);
    }

    protected Block topBlock(int x, int z) {
        return world.getBlockAt(x, world.getHighestBlockYAt(x, z, HeightMap.MOTION_BLOCKING), z);
    }

    /** Các block rắn trong hình cầu, sắp xếp từ gần tâm ra xa. */
    protected List<Block> sphereSolid(Location c, double r, double yScale) {
        List<Block> out = new ArrayList<>();
        int cx = c.getBlockX(), cy = c.getBlockY(), cz = c.getBlockZ();
        int ri = (int) Math.ceil(r), ry = (int) Math.ceil(r * yScale);
        double r2 = r * r;
        for (int x = -ri; x <= ri; x++)
            for (int z = -ri; z <= ri; z++)
                for (int y = -ry; y <= ry; y++) {
                    double dy = y / yScale;
                    if (x * x + z * z + dy * dy > r2) continue;
                    int by = cy + y;
                    if (by < world.getMinHeight() || by >= world.getMaxHeight()) continue;
                    Block bl = world.getBlockAt(cx + x, by, cz + z);
                    Material m = bl.getType();
                    if (m.isAir() || bl.isLiquid()) continue;
                    out.add(bl);
                }
        final double fx = c.getX(), fy = c.getY(), fz = c.getZ();
        out.sort(Comparator.comparingDouble(bl ->
                (bl.getX() + .5 - fx) * (bl.getX() + .5 - fx) + (bl.getY() + .5 - fy) * (bl.getY() + .5 - fy)
                        + (bl.getZ() + .5 - fz) * (bl.getZ() + .5 - fz)));
        return out;
    }

    /** Chiêu có ảnh hưởng người chơi khác không: ưu tiên skills.<tên>.affect-players, mặc định theo settings. */
    protected boolean hitPlayers() { return cfg.getBoolean("affect-players", plugin.settings().affectPlayers()); }

    protected void damageArea(Location c, double radius, double dmg, double knockback, boolean up) {
        boolean hitPlayers = hitPlayers();
        for (Entity e : world.getNearbyEntities(c, radius, radius, radius)) {
            if (!(e instanceof LivingEntity le) || e.equals(player) || e instanceof ArmorStand) continue;
            if (e instanceof Player pl && (!hitPlayers || pl.getGameMode() == GameMode.SPECTATOR)) continue;
            double dist = le.getLocation().distance(c);
            if (dist > radius) continue;
            double f = 1.0 - dist / radius * 0.7;
            le.damage(dm(dmg) * f, player);
            Vector v = le.getLocation().toVector().subtract(c.toVector());
            if (v.lengthSquared() < 1e-4) v = new Vector(0, 1, 0);
            v.normalize().multiply(knockback * f);
            if (up) v.setY(Math.abs(v.getY()) + 0.35 * f);
            le.setVelocity(v);
        }
    }

    /** Cả 4 góc chunk quanh c (bán kính r) đã nạp -> an toàn để quét block mà không ép nạp chunk. */
    protected boolean chunksLoaded(Location c, double r) {
        int x0 = (int) Math.floor(c.getX() - r) >> 4, x1 = (int) Math.floor(c.getX() + r) >> 4;
        int z0 = (int) Math.floor(c.getZ() - r) >> 4, z1 = (int) Math.floor(c.getZ() + r) >> 4;
        return world.isChunkLoaded(x0, z0) && world.isChunkLoaded(x0, z1) && world.isChunkLoaded(x1, z0) && world.isChunkLoaded(x1, z1);
    }

    /** Người chơi khác (không phải người dùng, không spectator) trong bán kính. */
    protected List<Player> others(Location c, double r) {
        List<Player> out = new ArrayList<>();
        for (Player p : playersNear(c, r)) if (!p.equals(player) && p.getGameMode() != GameMode.SPECTATOR) out.add(p);
        return out;
    }

    protected List<Player> playersNear(Location c, double r) {
        List<Player> out = new ArrayList<>();
        for (Player p : world.getPlayers()) if (p.getLocation().distanceSquared(c) <= r * r) out.add(p);
        return out;
    }

    protected void shake(Location c, double radius, float intensity, int ticks) {
        for (Player p : playersNear(c, radius)) plugin.packetFx().shake(p, intensity, ticks);
    }

    /** Đổi thời gian client (trời tối) cho người chơi gần đó; tự reset khi kỹ năng kết thúc. */
    protected void darken(Location c, double radius, long time) {
        for (Player p : playersNear(c, radius)) {
            p.setPlayerTime(time, false);
            darkened.add(p.getUniqueId());
        }
    }

    protected void sound(Location l, Sound s, float vol, float pitch) {
        world.playSound(l, s, SoundCategory.MASTER, vol, pitch);
    }

    protected Vector debrisVelocity(Location from, Location to, double speed, double up) {
        Vector v = to.toVector().subtract(from.toVector());
        if (v.lengthSquared() < 1e-4) v = new Vector(Math.random() - .5, 0, Math.random() - .5);
        v.setY(0).normalize().multiply(speed * (0.4 + Math.random()));
        v.setY(up * (0.5 + Math.random()));
        return v;
    }
}
