package com.youyimc.verticalrenderingculling.preload;

/**
 * Walks the chunks of a square around an origin, ring by ring, nearest first.
 *
 * <p>Ring {@code r} holds every chunk whose Chebyshev distance from the origin is exactly
 * {@code r}. Walking rings in order means the sections the player will see first are warmed
 * first, and a budget-limited pass still makes visible progress instead of only touching one
 * corner of the square.</p>
 *
 * <p>Offsets are returned packed into a {@code long} ({@code dx} in the high half,
 * {@code dz} in the low half) so a pass does not allocate per candidate.</p>
 */
public final class PreloadCursor {
    /** Returned by {@link #next()} when the square is exhausted. */
    public static final long EXHAUSTED = Long.MIN_VALUE;

    private int radius;
    private int ring;
    private int index;

    public int radius() {
        return radius;
    }

    public void reset() {
        radius = 0;
        ring = 0;
        index = 0;
    }

    /**
     * Sets the half-width of the walk. Shrinking restarts from the centre so the nearer
     * chunks are revisited first; growing keeps the current position and simply walks on
     * into the new rings.
     */
    public void setRadius(int newRadius) {
        int clamped = Math.max(0, newRadius);
        if (clamped < radius) {
            ring = 0;
            index = 0;
        }
        radius = clamped;
    }

    public boolean hasNext() {
        int r = ring;
        int i = index;
        while (r <= radius && i >= cellsInRing(r)) {
            r++;
            i = 0;
        }
        return r <= radius;
    }

    /**
     * @return packed {@code (dx, dz)} offset of the next chunk, or {@link #EXHAUSTED}
     */
    public long next() {
        while (ring <= radius && index >= cellsInRing(ring)) {
            ring++;
            index = 0;
        }
        if (ring > radius) {
            return EXHAUSTED;
        }
        return packCell(ring, index++);
    }

    public static int dx(long packed) {
        return (int) (packed >> 32);
    }

    public static int dz(long packed) {
        return (int) packed;
    }

    /** Number of chunks on ring {@code r}: one for the origin, {@code 8r} otherwise. */
    public static int cellsInRing(int r) {
        return r <= 0 ? 1 : 8 * r;
    }

    private static long packCell(int r, int i) {
        if (r == 0) {
            return pack(0, 0);
        }
        int edge = 2 * r;
        int side = i / edge;
        int offset = i % edge;
        int dx;
        int dz;
        switch (side) {
            case 0 -> {
                dx = -r + offset;
                dz = -r;
            }
            case 1 -> {
                dx = r;
                dz = -r + offset;
            }
            case 2 -> {
                dx = r - offset;
                dz = r;
            }
            default -> {
                dx = -r;
                dz = r - offset;
            }
        }
        return pack(dx, dz);
    }

    private static long pack(int dx, int dz) {
        return ((long) dx << 32) | (dz & 0xFFFFFFFFL);
    }
}
