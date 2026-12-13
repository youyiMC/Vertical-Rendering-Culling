package com.youyimc.verticalrenderingculling.culling.rules;

import com.youyimc.verticalrenderingculling.culling.CullingContext;
import com.youyimc.verticalrenderingculling.culling.CullingDecision;
import com.youyimc.verticalrenderingculling.culling.CullingKind;
import com.youyimc.verticalrenderingculling.culling.CullingRule;
import com.youyimc.verticalrenderingculling.culling.SectionBounds;

/**
 * BRD-style ellipsoid around the camera: full horizontal render distance, scaled
 * vertical distance. This is the baseline rule and never touches DH LODs.
 *
 * <p>Two section tests are supported:</p>
 * <ul>
 *   <li>{@link SectionTest#NEAREST_POINT}: exact intersection of the section AABB with
 *       the ellipsoid. Keeps every section that still has a visible corner.</li>
 *   <li>{@link SectionTest#CENTER}: BRD's horizontal-center test with the nearest Y.
 *       Culls more aggressively at the horizontal edge, at the cost of possible holes.</li>
 * </ul>
 */
public final class SphereCullRule implements CullingRule {
    public static final String ID = "default-sphere";

    public enum SectionTest {
        NEAREST_POINT,
        CENTER
    }

    private final int priority;
    private final double horizontalPaddingChunks;
    private final double verticalScale;
    private final SectionTest sectionTest;

    public SphereCullRule(int priority, double verticalScale) {
        this(priority, verticalScale, 0.25, SectionTest.NEAREST_POINT);
    }

    public SphereCullRule(int priority, double verticalScale, SectionTest sectionTest) {
        this(priority, verticalScale, 0.25, sectionTest);
    }

    public SphereCullRule(
            int priority,
            double verticalScale,
            double horizontalPaddingChunks,
            SectionTest sectionTest
    ) {
        this.priority = priority;
        this.verticalScale = Math.max(0.05, Math.min(2.0, verticalScale));
        this.horizontalPaddingChunks = Math.max(0.0, horizontalPaddingChunks);
        this.sectionTest = sectionTest == null ? SectionTest.NEAREST_POINT : sectionTest;
    }

    @Override
    public String id() {
        return ID;
    }

    @Override
    public int priority() {
        return priority;
    }

    @Override
    public CullingKind kind() {
        return CullingKind.SPHERE;
    }

    @Override
    public CullingDecision evaluate(CullingContext context, SectionBounds section) {
        double horizontalRadius = (context.renderDistanceChunks() + horizontalPaddingChunks)
                * SectionBounds.SECTION_SIZE;
        int verticalChunks = Math.max(1, (int) Math.round(context.renderDistanceChunks() * verticalScale));
        double verticalRadius = (verticalChunks + 0.5) * SectionBounds.SECTION_SIZE;

        double dx;
        double dz;
        if (sectionTest == SectionTest.CENTER) {
            dx = section.centerX() - context.cameraX();
            dz = section.centerZ() - context.cameraZ();
        } else {
            dx = section.nearestX(context.cameraX()) - context.cameraX();
            dz = section.nearestZ(context.cameraZ()) - context.cameraZ();
        }
        double dy = section.nearestY(context.cameraY()) - context.cameraY();

        double normalized = (dx * dx + dz * dz) / (horizontalRadius * horizontalRadius)
                + (dy * dy) / (verticalRadius * verticalRadius);
        return normalized > 1.0 ? CullingDecision.CULL : CullingDecision.PASS;
    }
}
