package com.youyimc.verticalrenderingculling.culling;

import com.youyimc.verticalrenderingculling.culling.rules.VerticalBandCullRule;
import com.youyimc.verticalrenderingculling.culling.strategy.StrategySpec;
import com.youyimc.verticalrenderingculling.culling.trigger.Trigger;

/**
 * Turns the user-facing strategy text into a rule.
 *
 * <pre>
 * when y&gt;=16 cull y&lt;0
 * when y&lt;-16 keep y&gt;0
 * 100|地表|when y&gt;=16 cull y&lt;0
 * </pre>
 *
 * <p>The arrow form ({@code when y>=16 -> cull y<0}) and a colon are accepted too, and the
 * target comparison accepts all five operators, so {@code y=64} is a single-section band.
 * Parsing itself lives in {@link StrategySpec}; this class only adapts it to the rule engine.</p>
 */
public final class RuleParser {
    private RuleParser() {
    }

    public static VerticalBandCullRule parse(String text, int priority) {
        return toRule(StrategySpec.parse(text, priority));
    }

    /** Builds the evaluable rule for an already parsed strategy. */
    public static VerticalBandCullRule toRule(StrategySpec spec) {
        String id = "brute-" + StrategySpec.token(spec.triggerComparison()) + StrategySpec.format(spec.triggerValue())
                + "-" + spec.action().token()
                + "-" + StrategySpec.token(spec.targetComparison()) + StrategySpec.format(spec.targetValue());
        return new VerticalBandCullRule(
                id,
                spec.name(),
                spec.trigger(),
                spec.action(),
                spec.bandMinY(),
                spec.bandMaxYExclusive(),
                spec.priority()
        );
    }

    public static boolean isValid(String text) {
        try {
            StrategySpec.parse(text, 0);
            return true;
        } catch (RuntimeException exception) {
            return false;
        }
    }

    /**
     * Exposes the parsed trigger for tests and diagnostics without exposing the pattern.
     */
    public static Trigger parseTriggerOnly(String text) {
        return StrategySpec.parse(text, 0).trigger();
    }
}
