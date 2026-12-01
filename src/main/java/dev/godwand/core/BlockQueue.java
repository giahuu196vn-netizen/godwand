package dev.godwand.core;

import java.util.ArrayDeque;
import java.util.Deque;

/** Hàng đợi công việc sửa block toàn cục, bị giới hạn max-blocks-per-tick. */
public final class BlockQueue {

    public static final class Budget {
        private int left;
        Budget(int left) { this.left = left; }
        public boolean take() { if (left <= 0) return false; left--; return true; }
        public int left() { return left; }
    }

    @FunctionalInterface
    public interface Job {
        /** @return true khi đã xong. Phải dừng ngay khi budget.take() trả về false. */
        boolean run(Budget budget);
    }

    private final Deque<Job> jobs = new ArrayDeque<>();

    public void submit(Job j) { jobs.addLast(j); }

    public int pending() { return jobs.size(); }

    public void tick(int maxBlocks) {
        Budget b = new Budget(maxBlocks);
        int n = jobs.size();
        for (int i = 0; i < n && b.left() > 0; i++) {
            Job j = jobs.pollFirst();
            if (j == null) break;
            if (!j.run(b)) jobs.addFirst(j); // job chưa xong -> giữ vị trí đầu hàng để giữ thứ tự FIFO
            if (b.left() <= 0) break;
        }
    }

    /** Chạy hết không giới hạn (dùng khi tắt plugin). */
    public void flush() {
        Budget b = new Budget(Integer.MAX_VALUE);
        Job j;
        while ((j = jobs.pollFirst()) != null) {
            try { j.run(b); } catch (Throwable ignored) { }
        }
    }
}
