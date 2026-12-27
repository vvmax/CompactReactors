package dev.compactreactors;

import net.minecraft.nbt.NBTTagCompound;

/** One restartable operation per locked layout. Construction encloses liquids before placing them. */
final class PocketOperation {
    static final int IDLE=0, BUILD=1, LIQUIDS=2, DRAIN=3, CLEAR=4;
    private int phase, cursor;

    interface Step {
        boolean drain();
        boolean visit(int phase, int slot);
    }

    boolean busy() { return phase != IDLE; }
    boolean removing() { return phase == DRAIN || phase == CLEAR; }
    void start() { phase=BUILD; cursor=0; }
    void remove() {
        if (removing()) return;
        // An unfinished build has never accepted fuel from the outer inventory.
        phase=busy() ? CLEAR : DRAIN;
        cursor=0;
    }

    // A failed step retains both the lock and the exact cell for the next attempt.
    boolean advance(int width, int height, int depth, Step step, int budget) {
        int volume=width*height*depth;
        while (busy() && budget-- > 0) {
            if (phase==DRAIN) {
                if (!step.drain()) return false;
                phase=CLEAR;
                continue;
            }
            int slot=PocketLayout.slot(cursor%width, cursor/(width*depth), cursor/width%depth);
            if (!step.visit(phase,slot)) return false;
            if (++cursor==volume) {
                cursor=0;
                phase=phase==BUILD ? LIQUIDS : IDLE;
            }
        }
        return true;
    }

    void write(NBTTagCompound n) {
        n.setInteger("PocketPhase",phase);
        n.setInteger("PocketCursor",cursor);
    }

    void read(NBTTagCompound n, int volume) {
        phase=n.getInteger("PocketPhase");
        cursor=n.getInteger("PocketCursor");
        if (phase<BUILD || phase>CLEAR) phase=IDLE;
        if (phase==IDLE || phase==DRAIN || cursor<0 || cursor>=volume) cursor=0;
    }
}
