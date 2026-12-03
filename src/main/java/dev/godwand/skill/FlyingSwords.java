package dev.godwand.skill;

import dev.godwand.core.Fx;
import dev.godwand.core.Scope;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.function.BiConsumer;

/** Tập kiếm (ItemDisplay) bay thẳng, cắm vào đất khi chạm, rồi biến mất. Dùng chung cho các chiêu kiếm vàng. */
final class FlyingSwords {
    static final class Sword {
        ItemDisplay d;
        Vector pos, vel;
        float scale;
        int age, stuckAge, stuckLife, maxAge;
        boolean stuck;
    }

    private final Scope scope;
    private final World world;
    private final ItemStack stack;
    private final List<Sword> list = new ArrayList<>();

    FlyingSwords(Scope scope, World world, Material mat) {
        this.scope = scope; this.world = world; this.stack = new ItemStack(mat);
    }

    int size() { return list.size(); }

    boolean spawn(Location from, Vector vel, float scale, int stuckLife) {
        ItemDisplay d = Fx.item(scope, from, stack, scale, 1);
        if (d == null) return false;
        Sword s = new Sword();
        s.d = d; s.pos = from.toVector(); s.vel = vel.clone(); s.scale = scale; s.stuckLife = stuckLife; s.maxAge = 200;
        Fx.aimItem(d, from, vel, scale, 1);
        list.add(s);
        return true;
    }

    void tick(BiConsumer<Sword, Location> onImpact, boolean trail) {
        for (Iterator<Sword> it = list.iterator(); it.hasNext(); ) {
            Sword s = it.next();
            s.age++;
            if (s.stuck) {
                s.stuckAge++;
                int left = s.stuckLife - s.stuckAge;
                if (left <= 0) { scope.remove(s.d); it.remove(); }
                else if (left < 8 && s.d.isValid()) Fx.aimItem(s.d, s.pos.toLocation(world), s.vel, s.scale * left / 8f + 0.05f, 1);
                continue;
            }
            s.pos.add(s.vel);
            Location l = s.pos.toLocation(world);
            Fx.aimItem(s.d, l, s.vel, s.scale, 1);
            Vector dn = s.vel.clone().normalize();
            Location tip = l.clone().add(dn.clone().multiply(s.scale * 0.35));
            if (trail) Fx.dustT(l, Color.fromRGB(255, 245, 170), Color.fromRGB(255, 180, 40), 1.5f, 1, 0.12);
            Block b = tip.getBlock();
            boolean hit = (!b.isPassable() && !b.isLiquid()) || s.age > s.maxAge || tip.getY() < world.getMinHeight() + 1;
            if (hit) {
                s.stuck = true;
                if (world.isChunkLoaded(tip.getBlockX() >> 4, tip.getBlockZ() >> 4)) onImpact.accept(s, tip);
                s.pos.add(dn.multiply(s.scale * 0.3));
                Fx.aimItem(s.d, s.pos.toLocation(world), s.vel, s.scale, 1);
            }
        }
    }

    void clear() { list.clear(); }
}
