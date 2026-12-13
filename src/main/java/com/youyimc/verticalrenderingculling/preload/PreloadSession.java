package com.youyimc.verticalrenderingculling.preload;

import com.youyimc.verticalrenderingculling.culling.rules.VerticalBandCullRule;

import java.util.ArrayList;
import java.util.List;

/**
 * Drives the progressive preload: decides which sections to warm, in which order, and how
 * many per pass.
 *
 * <p>The rule that is currently culling is the one whose boundary the player can cross, so
 * only active Y-band rules take part. For each of them the planner produces a plan; the plan
 * with the widest radius wins and defines the square that is walked. Within that square the
 * walk is nearest-first, so a budget-limited pass still warms what the player would see
 * first.</p>
 *
 * <p>Warming never changes visibility. It only asks the port to queue a mesh build, which is
 * why a section can be built while still culled. The crossing itself therefore becomes a
 * visibility flip instead of a build storm.</p>
 */
public final class PreloadSession {
    /** Passes to wait after the square was walked once before starting over. */
    private static final int RESTART_AFTER_EXHAUSTED_PASSES = 40;

    private final PreloadCursor cursor = new PreloadCursor();
    private final List<VerticalBandCullRule> activeBands = new ArrayList<>();
    private int[] rowBuffer = new int[16];

    private int originChunkX;
    private int originChunkZ;
    private boolean originSet;
    private int pass;
    private int exhaustedPass = -1;
    private int lastBacklog;

    /** Clears all walk state. Used by tests and when the world is unloaded. */
    public void reset() {
        cursor.reset();
        activeBands.clear();
        originSet = false;
        exhaustedPass = -1;
        pass = 0;
        lastBacklog = 0;
    }

    /** Radius of the square currently being walked, in chunks. Diagnostics only. */
    public int radiusChunks() {
        return cursor.radius();
    }

    /**
     * Sections the last pass wanted to warm but could not, because the client did not have their
     * chunk data yet.
     *
     * <p>This is the "cannot keep up" signal: {@code preloaded 0} with a non-zero backlog means the
     * preloader is behind, while {@code preloaded 0} and a zero backlog means there was nothing
     * left to build.</p>
     */
    public int backlog() {
        return lastBacklog;
    }

    /**
     * Runs one preload pass.
     *
     * @return how many sections were queued for a build
     */
    public int run(PreloadRequest request, List<VerticalBandCullRule> bands, WarmPort port) {
        pass++;
        lastBacklog = 0;

        PreloadPlan best = selectPlan(request, bands);
        if (best == null) {
            reset();
            return 0;
        }

        if (!originSet
                || originChunkX != request.centerChunkX()
                || originChunkZ != request.centerChunkZ()) {
            originChunkX = request.centerChunkX();
            originChunkZ = request.centerChunkZ();
            originSet = true;
            cursor.reset();
            exhaustedPass = -1;
        }
        cursor.setRadius(best.radiusChunks());

        if (!cursor.hasNext()) {
            if (exhaustedPass < 0) {
                exhaustedPass = pass;
                return 0;
            }
            if (pass - exhaustedPass < RESTART_AFTER_EXHAUSTED_PASSES) {
                return 0;
            }
            cursor.reset();
            cursor.setRadius(best.radiusChunks());
            exhaustedPass = -1;
        }

        int budget = Math.max(1, Math.min(best.sectionBudget(), request.maxSectionsPerPass()));

        int scanCap = Math.max(32, budget * 8);
        double maxVerticalDistance = Math.max(1, request.renderDistanceChunks()) * 16.0;
        int referenceSectionY = Math.floorDiv((int) Math.floor(request.cameraY()), 16);

        // The rows of a band only depend on the camera, so resolve them once per pass
        // instead of once per chunk column.
        int[] sectionRows = sectionRows(
                request.minSection(),
                request.maxSectionExclusive(),
                referenceSectionY,
                maxVerticalDistance,
                request.cameraY()
        );
        if (sectionRows.length == 0) {
            return 0;
        }

        int queued = 0;
        int missing = 0;
        int scanned = 0;
        while (queued < budget && scanned < scanCap && cursor.hasNext()) {
            long cell = cursor.next();
            scanned++;
            int chunkX = originChunkX + PreloadCursor.dx(cell);
            int chunkZ = originChunkZ + PreloadCursor.dz(cell);

            for (int rowIndex = 0; rowIndex < sectionRows.length && queued < budget; rowIndex++) {
                WarmOutcome outcome = port.warm(chunkX, sectionRows[rowIndex], chunkZ);
                if (outcome == WarmOutcome.QUEUED) {
                    queued++;
                } else if (outcome == WarmOutcome.MISSING_DATA) {
                    missing++;
                }
            }
        }
        lastBacklog = missing;
        return queued;
    }

    private PreloadPlan selectPlan(PreloadRequest request, List<VerticalBandCullRule> bands) {
        activeBands.clear();
        PreloadPlan best = null;

        for (int i = 0, size = bands.size(); i < size; i++) {
            VerticalBandCullRule band = bands.get(i);
            // Only a rule that is currently culling has a boundary worth approaching.
            if (!band.trigger().isActive(request.cameraY())) {
                continue;
            }
            double boundaryY = band.trigger().boundaryY();
            if (!Double.isFinite(boundaryY)) {
                continue;
            }
            PreloadPlan plan = PreloadPlanner.plan(
                    request.cameraY(),
                    boundaryY,
                    request.renderDistanceChunks(),
                    request.leadDistanceBlocks(),
                    request.strategy(),
                    request.maxSectionsPerPass()
            );
            if (!plan.active()) {
                continue;
            }
            activeBands.add(band);
            if (best == null || plan.radiusChunks() > best.radiusChunks()) {
                best = plan;
            }
        }
        return best;
    }

    /**
     * Merges the rows of every active band into one list, dropping rows that are outside the
     * render distance anyway and rows that two bands share. Result is nearest-first.
     */
    private int[] sectionRows(
            int minSection,
            int maxSectionExclusive,
            int referenceSectionY,
            double maxVerticalDistanceBlocks,
            double cameraY
    ) {
        int needed = 0;
        for (int i = 0; i < activeBands.size(); i++) {
            VerticalBandCullRule band = activeBands.get(i);
            needed += PreloadBand.sectionsFor(
                    band.minY(), band.maxYExclusive(), minSection, maxSectionExclusive, referenceSectionY
            ).length;
        }
        if (needed == 0) {
            return PreloadBand.empty();
        }
        if (rowBuffer.length < needed) {
            rowBuffer = new int[Math.max(needed, 16)];
        }

        int count = 0;
        for (int i = 0; i < activeBands.size(); i++) {
            VerticalBandCullRule band = activeBands.get(i);
            int[] rows = PreloadBand.sectionsFor(
                    band.minY(), band.maxYExclusive(), minSection, maxSectionExclusive, referenceSectionY
            );
            for (int row : rows) {
                double center = row * 16.0 + 8.0;
                if (Math.abs(center - cameraY) > maxVerticalDistanceBlocks) {
                    continue;
                }
                if (!contains(rowBuffer, count, row)) {
                    rowBuffer[count++] = row;
                }
            }
        }

        int[] result = new int[count];
        System.arraycopy(rowBuffer, 0, result, 0, count);
        sortByDistance(result, referenceSectionY);
        return result;
    }

    private static boolean contains(int[] values, int count, int value) {
        for (int i = 0; i < count; i++) {
            if (values[i] == value) {
                return true;
            }
        }
        return false;
    }

    private static void sortByDistance(int[] rows, int reference) {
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
}
