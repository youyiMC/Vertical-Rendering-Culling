package com.youyimc.verticalrenderingculling.culling;

/**
 * World-space bounds of a 16x16x16 render section.
 *
 * <p>Minimum coordinates are inclusive, maximum coordinates are exclusive. This makes
 * band checks unambiguous at a block boundary: a section covering y=0..15 has
 * {@code minY == 0} and {@code maxY == 16}.</p>
 */
public record SectionBounds(int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
    public static final int SECTION_SIZE = 16;

    public SectionBounds {
        if (maxX <= minX || maxY <= minY || maxZ <= minZ) {
            throw new IllegalArgumentException("Section bounds must be non-empty");
        }
    }

    public static SectionBounds forSection(int sectionX, int sectionY, int sectionZ) {
        int minX = sectionX << 4;
        int minY = sectionY << 4;
        int minZ = sectionZ << 4;
        return new SectionBounds(
                minX, minY, minZ,
                minX + SECTION_SIZE, minY + SECTION_SIZE, minZ + SECTION_SIZE
        );
    }

    public double nearestX(double value) {
        return clamp(value, minX, maxX);
    }

    public double nearestY(double value) {
        return clamp(value, minY, maxY);
    }

    public double nearestZ(double value) {
        return clamp(value, minZ, maxZ);
    }

    public double centerX() {
        return (minX + maxX) * 0.5;
    }

    public double centerZ() {
        return (minZ + maxZ) * 0.5;
    }

    public boolean containsY(int blockY) {
        return blockY >= minY && blockY < maxY;
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }
}
