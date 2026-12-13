package com.youyimc.verticalrenderingculling.preload;

import com.youyimc.verticalrenderingculling.culling.RuleParser;
import com.youyimc.verticalrenderingculling.culling.rules.VerticalBandCullRule;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PreloadSessionTest {
    private static final int MIN_SECTION = -4;
    private static final int MAX_SECTION = 20;

    @Test
    void doesNothingWhileTheRuleIsNotCulling() {
        PreloadSession session = new PreloadSession();
        RecordingPort port = new RecordingPort();

        // y=10 is below the trigger, so the rule is inactive and nothing is being culled.
        int queued = session.run(request(10, 4, 8), bands("when y>=16 cull y<0"), port);

        assertEquals(0, queued);
        assertTrue(port.warmed.isEmpty());
    }

    @Test
    void warmsTheCentreColumnBeforeTheRings() {
        PreloadSession session = new PreloadSession();
        RecordingPort port = new RecordingPort();

        int queued = session.run(request(16, 4, 8), bands("when y>=16 cull y<0"), port);

        assertEquals(8, queued);
        List<String> first = port.warmed.subList(0, 3);
        assertEquals(List.of("0/-1/0", "0/-2/0", "0/-3/0"), first);
    }

    @Test
    void respectsThePerPassBudget() {
        PreloadSession session = new PreloadSession();
        RecordingPort port = new RecordingPort();

        assertEquals(2, session.run(request(16, 4, 2), bands("when y>=16 cull y<0"), port));
        assertEquals(2, port.warmed.size());
    }

    @Test
    void onlyActiveBandsParticipate() {
        PreloadSession session = new PreloadSession();
        RecordingPort port = new RecordingPort();

        // The first rule is active at y=16, the second one only below y=-16.
        int queued = session.run(
                request(16, 4, 8),
                bands("when y>=16 cull y<0", "when y<-16 cull y>0"),
                port
        );

        assertTrue(queued > 0);
        for (String key : port.warmed) {
            int row = Integer.parseInt(key.split("/")[1]);
            assertTrue(row < 0, "the inactive y>0 band was used: " + key);
        }
    }

    @Test
    void skipsRowsOutsideTheRenderDistance() {
        PreloadSession session = new PreloadSession();
        RecordingPort port = new RecordingPort();

        // Render distance 2 means only 32 blocks of vertical reach, so y=-2 is out of range.
        session.run(request(16, 2, 8), bands("when y>=16 cull y<0"), port);

        Set<Integer> rows = new HashSet<>();
        for (String key : port.warmed) {
            rows.add(Integer.parseInt(key.split("/")[1]));
        }
        assertEquals(Set.of(-1), rows);
    }

    @Test
    void returnsZeroWithoutBands() {
        PreloadSession session = new PreloadSession();
        assertEquals(0, session.run(request(16, 4, 8), List.of(), new RecordingPort()));
    }

    /**
     * "Queued nothing" and "could not keep up" both report {@code preload 0}; the backlog is what
     * tells them apart on the F3 screen.
     */
    @Test
    void sectionsWhoseDataHasNotArrivedCountAsBacklog() {
        PreloadSession session = new PreloadSession();
        AlwaysMissingPort port = new AlwaysMissingPort();

        int queued = session.run(request(16, 4, 8), bands("when y>=16 cull y<0"), port);

        assertEquals(0, queued);
        assertTrue(session.backlog() > 0, "nothing queued and nothing missing is the 'all built' case");
    }

    @Test
    void aFullyBuiltWindowReportsNoBacklog() {
        PreloadSession session = new PreloadSession();

        int queued = session.run(request(16, 4, 8), bands("when y>=16 cull y<0"), new RecordingPort());

        assertTrue(queued > 0);
        assertEquals(0, session.backlog());
    }

    @Test
    void backlogIsRecomputedEveryPass() {
        PreloadSession session = new PreloadSession();

        session.run(request(16, 4, 8), bands("when y>=16 cull y<0"), new AlwaysMissingPort());
        assertTrue(session.backlog() > 0);

        // Same session, but this pass the data is there: the backlog must not be sticky.
        session.run(request(16, 4, 8), bands("when y>=16 cull y<0"), new RecordingPort());
        assertEquals(0, session.backlog());
    }

    @Test
    void backlogDropsWhenTheWindowCloses() {
        PreloadSession session = new PreloadSession();

        session.run(request(16, 4, 8), bands("when y>=16 cull y<0"), new AlwaysMissingPort());
        assertTrue(session.backlog() > 0);

        // y=10 is below the trigger, so no rule is culling and the preload window closes.
        session.run(request(10, 4, 8), bands("when y>=16 cull y<0"), new AlwaysMissingPort());
        assertEquals(0, session.backlog());
    }

    private static PreloadRequest request(double cameraY, int renderDistance, int maxSectionsPerPass) {
        return new PreloadRequest(
                cameraY,
                0,
                0,
                renderDistance,
                MIN_SECTION,
                MAX_SECTION,
                64,
                PreloadStrategy.AGGRESSIVE,
                maxSectionsPerPass
        );
    }

    private static List<VerticalBandCullRule> bands(String... rules) {
        List<VerticalBandCullRule> parsed = new ArrayList<>();
        for (String rule : rules) {
            parsed.add(RuleParser.parse(rule, 100));
        }
        return parsed;
    }

    /**
     * Records what the session asked for and refuses duplicates, which is how the real port
     * behaves once a section is already queued.
     */
    private static final class RecordingPort implements WarmPort {
        private final List<String> warmed = new ArrayList<>();
        private final Set<String> seen = new HashSet<>();
        private final Set<String> missing = new HashSet<>();

        @Override
        public WarmOutcome warm(int sectionX, int sectionY, int sectionZ) {
            String key = sectionX + "/" + sectionY + "/" + sectionZ;
            if (missing.contains(key)) {
                return WarmOutcome.MISSING_DATA;
            }
            if (!seen.add(key)) {
                return WarmOutcome.ALREADY_READY;
            }
            warmed.add(key);
            return WarmOutcome.QUEUED;
        }

        RecordingPort missingData(String... keys) {
            missing.addAll(List.of(keys));
            return this;
        }
    }

    /** Simulates a client that has not received any of the chunk data the band covers. */
    private static final class AlwaysMissingPort implements WarmPort {
        @Override
        public WarmOutcome warm(int sectionX, int sectionY, int sectionZ) {
            return WarmOutcome.MISSING_DATA;
        }
    }
}
