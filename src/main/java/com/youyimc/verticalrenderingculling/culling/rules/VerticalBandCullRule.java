package com.youyimc.verticalrenderingculling.culling.rules;

import com.youyimc.verticalrenderingculling.culling.CullingContext;
import com.youyimc.verticalrenderingculling.culling.CullingDecision;
import com.youyimc.verticalrenderingculling.culling.CullingKind;
import com.youyimc.verticalrenderingculling.culling.CullingRule;
import com.youyimc.verticalrenderingculling.culling.SectionBounds;
import com.youyimc.verticalrenderingculling.culling.strategy.StrategyAction;
import com.youyimc.verticalrenderingculling.culling.trigger.Trigger;

/**
 * Acts on every section that lies completely inside a Y band while its trigger is active.
 *
 * <p>The band is half-open [minY, maxY). A section straddling the boundary is kept, which
 * avoids cutting a hole through the section the player can still see. The progressive preload
 * planner is responsible for warming those sections before the trigger flips.</p>
 *
 * <p>{@link StrategyAction#CULL} is the classic brute-force rule; {@link StrategyAction#KEEP}
 * is its inverse and exists so a user strategy can protect a band from other rules.</p>
 */
public final class VerticalBandCullRule implements CullingRule {
    private final String id;
    private final String displayName;
    private final Trigger trigger;
    private final StrategyAction action;
    private final int minY;
    private final int maxYExclusive;
    private final int priority;

    /** Convenience for a plain culling rule without a user-facing name. */
    public VerticalBandCullRule(
            String id,
            Trigger trigger,
            int minY,
            int maxYExclusive,
            int priority
    ) {
        this(id, "", trigger, StrategyAction.CULL, minY, maxYExclusive, priority);
    }

    public VerticalBandCullRule(
            String id,
            String displayName,
            Trigger trigger,
            StrategyAction action,
            int minY,
            int maxYExclusive,
            int priority
    ) {
        if (minY >= maxYExclusive) {
            throw new IllegalArgumentException("Culling band is empty");
        }
        this.id = id;
        this.displayName = displayName == null ? "" : displayName;
        this.trigger = trigger;
        this.action = action == null ? StrategyAction.CULL : action;
        this.minY = minY;
        this.maxYExclusive = maxYExclusive;
        this.priority = priority;
    }

    @Override
    public String id() {
        return id;
    }

    /** User-visible name; never used for evaluation. */
    public String displayName() {
        return displayName;
    }

    @Override
    public int priority() {
        return priority;
    }

    public Trigger trigger() {
        return trigger;
    }

    public StrategyAction action() {
        return action;
    }

    public int minY() {
        return minY;
    }

    public int maxYExclusive() {
        return maxYExclusive;
    }

    @Override
    public CullingKind kind() {
        return action == StrategyAction.KEEP ? CullingKind.PROTECT : CullingKind.BRUTE;
    }

    @Override
    public CullingDecision evaluate(CullingContext context, SectionBounds section) {
        if (!trigger.isActive(context.cameraY())) {
            return CullingDecision.PASS;
        }
        boolean fullyInsideBand = section.minY() >= minY && section.maxY() <= maxYExclusive;
        if (!fullyInsideBand) {
            return CullingDecision.PASS;
        }
        return action == StrategyAction.KEEP ? CullingDecision.KEEP : CullingDecision.CULL;
    }

    @Override
    public String toString() {
        String label = displayName.isEmpty() ? id : displayName;
        return label + ": when " + trigger.describe() + " " + action.token()
                + " y in [" + minY + ", " + maxYExclusive + ") @" + priority;
    }
}
