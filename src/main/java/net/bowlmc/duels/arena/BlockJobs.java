package net.bowlmc.duels.arena;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.function.IntConsumer;
import java.util.function.IntPredicate;
import java.util.function.IntSupplier;

/** Trabajos de muchos bloques repartidos en ticks, uno detras de otro. */
final class BlockJobs {
    /** El agua puede volver a entrar mientras se limpia: se repasa hasta que no cambie nada. */
    private static final int MAX_PASSES = 4;

    private static final class Job {
        final int size;
        final IntPredicate block;
        final IntConsumer done;
        int next;
        int changed;
        int total;
        int passes = 1;

        Job(int size, IntPredicate block, IntConsumer done) {
            this.size = size;
            this.block = block;
            this.done = done;
        }
    }

    private final Deque<Job> jobs = new ArrayDeque<>();
    private final IntSupplier perTick;

    BlockJobs(IntSupplier perTick) {
        this.perTick = perTick;
    }

    /** @param block arregla ese bloque y dice si lo ha cambiado; {@code done} recibe cuantos cambio en total */
    void add(int size, IntPredicate block, IntConsumer done) {
        jobs.add(new Job(size, block, done));
    }

    void tick() {
        int budget = perTick.getAsInt();
        while (budget > 0 && !jobs.isEmpty()) {
            Job j = jobs.peek();
            for (; budget > 0 && j.next < j.size; j.next++, budget--) {
                if (j.block.test(j.next)) {
                    j.changed++;
                }
            }
            if (j.next < j.size) {
                return;
            }
            j.total += j.changed;
            if (j.changed > 0 && j.passes < MAX_PASSES) {
                j.passes++;
                j.changed = 0;
                j.next = 0;
            } else {
                jobs.poll();
                j.done.accept(j.total);
            }
        }
    }
}
