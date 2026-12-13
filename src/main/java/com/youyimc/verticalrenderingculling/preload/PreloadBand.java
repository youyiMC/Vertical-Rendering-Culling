package com.youyimc.verticalrenderingculling.preload;

/**
 * Turns a block-level Y band into the list of section rows that have to be warmed.
 *
 * <p>Bands from the rule parser can be unbounded ({@code y<0} produces
 * {@code Integer.MIN_VALUE} as its lower edge), so everything is clamped to the world's
 * section range first. The result is ordered by distance to the reference section so the
 * rows closest to the camera are warmed first.</p>
 */
public final class PreloadBand {
    /** Hard cap so a pathological band can never allocate a huge array. */
    private static final int MAX_ROWS = 64;

    private PreloadBand() {
    }

    public static int[] sectionsFor(
            int bandMinY,
            int bandMaxExclusive,
            int minSection,
            int maxSectionExclusive,
            int referenceSectionY
    ) {
        int first = (int) Math.max(minSection, Math.floorDiv((long) bandMinY, 16L));
        int last = (int) Math.min(maxSectionExclusive, ceilDiv16(bandMaxExclusive));
        int count = last - first;
        if (count <= 0) {
            return EMPTY;
        }
        if (count > MAX_ROWS) {
            count = MAX_ROWS;
            last = first + count;
        }

        int[] rows = new int[count];
        for (int i = 0; i < count; i++) {
            rows[i] = first + i;
        }
        sortByDistance(rows, referenceSectionY);
        return rows;
    }

    private static final int[] EMPTY = new int[0];

    public static int[] empty() {
        return EMPTY;
    }

    private static void sortByDistance(int[] rows, int reference) {
        // Insertion sort: the array holds at most MAX_ROWS entries and is almost sorted
        // already (a monotonic run), so this stays cheaper than boxing into a comparator.
        for (int i = 1; i < rows.length; i++) {
            int value = rows[i];
            int distance = Math.abs(value - reference);
            int j = i - 1;
            while (j >= 0 && Math.abs(rows[j] - reference) > distance) {
                rows[j + 1] = rows[j];
                j--;
            }
            rows[j + 1] = value;
        }
    }

    private static long ceilDiv16(long value) {
        return -Math.floorDiv(-value, 16L);
    }
}
