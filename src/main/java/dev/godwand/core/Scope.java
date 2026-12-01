package dev.godwand.core;

import org.bukkit.entity.Display;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/** Sở hữu mọi Display của một lần dùng kỹ năng -> dọn sạch đảm bảo, có trần số lượng. */
public final class Scope {
    private static final AtomicInteger TOTAL = new AtomicInteger();

    private final List<Display> list = new ArrayList<>();
    private final int max, totalMax;

    public Scope(int max, int totalMax) { this.max = max; this.totalMax = totalMax; }

    public boolean canSpawn() { return list.size() < max && TOTAL.get() < totalMax; }

    public <T extends Display> T add(T d) { list.add(d); TOTAL.incrementAndGet(); return d; }

    public void remove(Display d) {
        if (d == null) return;
        if (list.remove(d)) TOTAL.decrementAndGet();
        d.remove();
    }

    public int size() { return list.size(); }
    public static int total() { return TOTAL.get(); }

    public void clear() {
        for (Display d : list) d.remove();
        TOTAL.addAndGet(-list.size());
        list.clear();
    }
}
