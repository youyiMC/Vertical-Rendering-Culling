package com.youyimc.verticalrenderingculling.preload;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

class PreloadBandTest {
    private static final int MIN_SECTION = -4;
    private static final int MAX_SECTION = 20;

    @Test
    void clampsAnUnboundedBandToTheWorldHeight() {
        int[] rows = PreloadBand.sectionsFor(Integer.MIN_VALUE, 0, MIN_SECTION, MAX_SECTION, 1);
        assertArrayEquals(new int[]{-1, -2, -3, -4}, rows);
    }

    @Test
    void clampsAnUnboundedUpperEdgeToo() {
        int[] rows = PreloadBand.sectionsFor(0, Integer.MAX_VALUE, MIN_SECTION, MAX_SECTION, 0);
        assertEquals(MAX_SECTION, rows.length);
        assertEquals(0, rows[0]);
    }

    @Test
    void ordersRowsNearestToTheReferenceFirst() {
        // Distances to section -3: -4 -> 1, -2 -> 1, -1 -> 2. Ties keep the original order.
        int[] rows = PreloadBand.sectionsFor(-64, 0, MIN_SECTION, MAX_SECTION, -3);
        assertArrayEquals(new int[]{-3, -4, -2, -1}, rows);
    }

    @Test
    void anEmptyBandProducesNoRows() {
        int[] rows = PreloadBand.sectionsFor(400, 500, MIN_SECTION, MAX_SECTION, 0);
        assertEquals(0, rows.length);
    }

    @Test
    void aBandOutsideTheWorldProducesNoRows() {
        int[] rows = PreloadBand.sectionsFor(Integer.MIN_VALUE, -1000, MIN_SECTION, MAX_SECTION, 0);
        assertEquals(0, rows.length);
    }
}
