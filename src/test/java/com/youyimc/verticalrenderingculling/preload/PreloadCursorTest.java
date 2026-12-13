package com.youyimc.verticalrenderingculling.preload;

import org.junit.jupiter.api.Test;

import java.util.LinkedHashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PreloadCursorTest {
    @Test
    void walksEveryChunkOfTheSquareExactlyOnce() {
        for (int radius = 0; radius <= 5; radius++) {
            PreloadCursor cursor = new PreloadCursor();
            cursor.setRadius(radius);

            Set<String> visited = new LinkedHashSet<>();
            while (cursor.hasNext()) {
                long cell = cursor.next();
                visited.add(PreloadCursor.dx(cell) + "," + PreloadCursor.dz(cell));
            }

            int side = radius * 2 + 1;
            assertEquals(side * side, visited.size(), "radius " + radius);
            for (int dx = -radius; dx <= radius; dx++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    assertTrue(visited.contains(dx + "," + dz), "missing " + dx + "," + dz);
                }
            }
        }
    }

    @Test
    void startsAtTheCentreAndExpandsByRings() {
        PreloadCursor cursor = new PreloadCursor();
        cursor.setRadius(2);

        long first = cursor.next();
        assertEquals(0, PreloadCursor.dx(first));
        assertEquals(0, PreloadCursor.dz(first));

        // The next ring is every offset with Chebyshev distance 1.
        for (int i = 0; i < PreloadCursor.cellsInRing(1); i++) {
            long cell = cursor.next();
            int dx = PreloadCursor.dx(cell);
            int dz = PreloadCursor.dz(cell);
            assertEquals(1, Math.max(Math.abs(dx), Math.abs(dz)));
        }
    }

    @Test
    void shrinkingTheRadiusRestartsFromTheCentre() {
        PreloadCursor cursor = new PreloadCursor();
        cursor.setRadius(4);
        for (int i = 0; i < 20; i++) {
            cursor.next();
        }

        cursor.setRadius(1);
        long cell = cursor.next();
        assertEquals(0, PreloadCursor.dx(cell));
        assertEquals(0, PreloadCursor.dz(cell));
    }

    @Test
    void growingTheRadiusKeepsWalking() {
        PreloadCursor cursor = new PreloadCursor();
        cursor.setRadius(1);
        for (int i = 0; i < PreloadCursor.cellsInRing(0) + PreloadCursor.cellsInRing(1); i++) {
            cursor.next();
        }
        assertFalse(cursor.hasNext());

        cursor.setRadius(2);
        assertTrue(cursor.hasNext());
    }

    @Test
    void exhaustsAtTheEdge() {
        PreloadCursor cursor = new PreloadCursor();
        cursor.setRadius(0);
        cursor.next();
        assertFalse(cursor.hasNext());
        assertEquals(PreloadCursor.EXHAUSTED, cursor.next());
    }
}
