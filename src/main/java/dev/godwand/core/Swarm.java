package dev.godwand.core;

import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/** Tập hợp các Piece của một kỹ năng. Cập nhật vật lý đạn đạo + dọn mảnh hết đời mỗi tick. */
public final class Swarm {
    private final World world;
    private final Scope scope;
    private final List<Piece> pieces = new ArrayList<>();

    public Swarm(World world, Scope scope) { this.world = world; this.scope = scope; }

    public Piece spawn(Location l, BlockData data, float size) {
        BlockDisplay d = Fx.block(scope, l, data, size, size, size, new Quaternionf(), 2);
        if (d == null) return null;
        Piece p = new Piece(d, l, size);
        pieces.add(p);
        return p;
    }

    public Piece debris(Location l, BlockData data, Vector vel, int life) {
        Piece p = spawn(l, data, (float) Util.rnd(0.55, 1.0));
        if (p != null) p.launch(vel, life);
        return p;
    }

    public List<Piece> all() { return pieces; }
    public int size() { return pieces.size(); }

    public void kill(Piece p) {
        pieces.remove(p);
        scope.remove(p.display);
    }

    public void tick() {
        for (Iterator<Piece> it = pieces.iterator(); it.hasNext(); ) {
            Piece p = it.next();
            p.age++;
            if (p.ballistic) {
                p.vel.setY(p.vel.getY() - 0.06);
                p.vel.multiply(0.985);
                p.pos.add(p.vel);
            }
            if (p.life > 0 && p.age >= p.life) {
                it.remove();
                scope.remove(p.display);
                continue;
            }
            p.render(world);
        }
    }

    public void clear() { pieces.clear(); }
}
