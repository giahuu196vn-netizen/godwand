package dev.godwand.skill;

import dev.godwand.core.Fx;
import dev.godwand.core.Scope;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.List;

/** Đóng băng mục tiêu + khung lập phương viền sáng bao quanh từng mục tiêu. Luôn trả lại AI khi release(). */
final class ChronoCages {
    private static final class Cage {
        LivingEntity e;
        boolean hadAI;
        final BlockDisplay[] edges = new BlockDisplay[12];
        Location lastPos;
    }

    private final Scope scope;
    private final World world;
    private final List<Cage> cages = new ArrayList<>();
    private final BlockData edge = Bukkit.createBlockData(Material.WHITE_STAINED_GLASS);

    ChronoCages(Scope scope, World world) { this.scope = scope; this.world = world; }

    int size() { return cages.size(); }

    List<LivingEntity> targets() {
        List<LivingEntity> out = new ArrayList<>();
        for (Cage c : cages) if (c.e.isValid()) out.add(c.e);
        return out;
    }

    void add(LivingEntity le) {
        Cage c = new Cage();
        c.e = le;
        if (le instanceof Mob m) { c.hadAI = m.hasAI(); m.setAI(false); }
        else if (le instanceof Player) le.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 20 * 60, 9, false, false, false));
        Location l = le.getLocation();
        BoundingBox bb = le.getBoundingBox();
        Location corner = l.clone();
        for (int k = 0; k < 12; k++) c.edges[k] = Fx.bright(Fx.beam(scope, corner, corner.clone().add(0.1, 0.1, 0.1), 0.06f, edge));
        cages.add(c);
        layout(c);
    }

    /** Dựng/cập nhật 12 cạnh của khối lập phương quanh thực thể (mỗi vài tick). */
    void update() {
        for (Cage c : cages) {
            if (!c.e.isValid()) continue;
            Location l = c.e.getLocation();
            if (c.lastPos == null || c.lastPos.distanceSquared(l) > 0.04) layout(c);
            if (c.e instanceof Mob) c.e.setVelocity(new Vector(0, Math.min(0, c.e.getVelocity().getY()), 0));
        }
    }

    private void layout(Cage c) {
        BoundingBox bb = c.e.getBoundingBox();
        double pad = 0.45;
        double x0 = bb.getMinX() - pad, x1 = bb.getMaxX() + pad, y0 = bb.getMinY() - pad, y1 = bb.getMaxY() + pad, z0 = bb.getMinZ() - pad, z1 = bb.getMaxZ() + pad;
        Location[] p = new Location[8];
        for (int i = 0; i < 8; i++) p[i] = new Location(world, (i & 1) == 0 ? x0 : x1, (i & 2) == 0 ? y0 : y1, (i & 4) == 0 ? z0 : z1);
        int k = 0;
        for (int i = 0; i < 8; i++) for (int bit = 1; bit <= 4; bit <<= 1) if ((i & bit) == 0) Fx.updateBeam(c.edges[k++], p[i], p[i | bit], 0.07f, 2);
        c.lastPos = c.e.getLocation();
    }

    /** Vỡ khung: trả toạ độ tâm các cạnh để dựng mảnh văng; xoá display. */
    List<Location> shatter() {
        List<Location> out = new ArrayList<>();
        for (Cage c : cages) {
            for (BlockDisplay d : c.edges) if (d != null && d.isValid()) { out.add(d.getLocation()); scope.remove(d); }
        }
        return out;
    }

    /** Trả lại AI/hiệu ứng. Gọi trong onEnd (idempotent). */
    void release() {
        for (Cage c : cages) {
            if (c.e instanceof Mob m && c.e.isValid()) m.setAI(c.hadAI);
            if (c.e instanceof Player p) p.removePotionEffect(PotionEffectType.SLOWNESS);
            for (BlockDisplay d : c.edges) if (d != null) scope.remove(d);
        }
        cages.clear();
    }
}
