package com.youyimc.verticalrenderingculling.culling;

import com.youyimc.verticalrenderingculling.culling.rules.VerticalBandCullRule;

import java.util.ArrayList;
import java.util.List;

/**
 * Evaluates all applicable rules and resolves conflicts by priority.
 */
public final class RuleSet {
    public enum TieBreaker {
        KEEP_WINS,
        CULL_WINS
    }

    private final List<CullingRule> rules;
    private final List<VerticalBandCullRule> verticalBands;
    private final TieBreaker tieBreaker;

    public RuleSet(List<CullingRule> rules, TieBreaker tieBreaker) {
        this.rules = List.copyOf(rules);
        this.tieBreaker = tieBreaker;

        List<VerticalBandCullRule> bands = new ArrayList<>();
        for (CullingRule rule : this.rules) {
            if (rule instanceof VerticalBandCullRule band) {
                bands.add(band);
            }
        }
        this.verticalBands = List.copyOf(bands);
    }

    public static RuleSet empty() {
        return new RuleSet(List.of(), TieBreaker.KEEP_WINS);
    }

    public List<CullingRule> rules() {
        return rules;
    }

    /**
     * The Y-band rules, resolved once at construction so the preload pass can iterate them
     * without filtering the whole rule list every frame.
     */
    public List<VerticalBandCullRule> verticalBands() {
        return verticalBands;
    }

    public CullingDecision evaluate(CullingContext context, SectionBounds section) {
        return evaluate(context, section, null, false);
    }

    /**
     * Same as {@link #evaluate(CullingContext, SectionBounds)}, additionally reporting the
     * winning rule into {@code trace} when it is not {@code null}.
     */
    public CullingDecision evaluate(CullingContext context, SectionBounds section, CullingTrace trace) {
        return evaluate(context, section, trace, false);
    }

    /**
     * Evaluates the rules, optionally ignoring every Y-band rule.
     *
     * <p>The skip exists for the shader guard: under an active shader pack the LOD takeover fills
     * the holes in the G-buffer but not in the shadow map, so the vertical strategies are paused
     * while the baseline sphere keeps working. Both CULL and KEEP band rules are skipped — the
     * strategy system as a whole is what gets suspended, not just its culling half.</p>
     */
    public CullingDecision evaluate(
            CullingContext context,
            SectionBounds section,
            CullingTrace trace,
            boolean skipVerticalBands
    ) {
        CullingDecision winner = CullingDecision.PASS;
        int winnerPriority = Integer.MIN_VALUE;
        CullingRule winnerRule = null;

        for (CullingRule rule : rules) {
            if (skipVerticalBands && rule instanceof VerticalBandCullRule) {
                continue;
            }
            CullingDecision decision = rule.evaluate(context, section);
            if (decision == CullingDecision.PASS) {
                continue;
            }
            if (winnerRule == null || rule.priority() > winnerPriority) {
                winner = decision;
                winnerPriority = rule.priority();
                winnerRule = rule;
            } else if (rule.priority() == winnerPriority) {
                winner = tieBreaker == TieBreaker.KEEP_WINS
                        ? mergeKeepWins(winner, decision)
                        : mergeCullWins(winner, decision);
            }
        }

        if (trace != null) {
            trace.set(winner, winnerRule == null ? "" : winnerRule.id(),
                    winnerRule == null ? CullingKind.OTHER : winnerRule.kind());
        }
        return winner;
    }

    private static CullingDecision mergeKeepWins(CullingDecision first, CullingDecision second) {
        if (first == CullingDecision.KEEP || second == CullingDecision.KEEP) {
            return CullingDecision.KEEP;
        }
        return CullingDecision.CULL;
    }

    private static CullingDecision mergeCullWins(CullingDecision first, CullingDecision second) {
        if (first == CullingDecision.CULL || second == CullingDecision.CULL) {
            return CullingDecision.CULL;
        }
        return CullingDecision.KEEP;
    }
}
