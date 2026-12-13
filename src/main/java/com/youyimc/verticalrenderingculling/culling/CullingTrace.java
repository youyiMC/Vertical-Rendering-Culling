package com.youyimc.verticalrenderingculling.culling;

/**
 * Optional, reusable output slot that records <em>which</em> rule produced a decision.
 *
 * <p>This exists purely for diagnostics. Allocating a result object per section would put
 * the debug feature on the hot path, so the engine writes into a thread-local instance and
 * the caller reads it immediately. Pass {@code null} when tracing is not needed and the
 * whole path stays allocation-free.</p>
 *
 * <p>Not thread-safe by design: one instance per thread, valid only until the next
 * evaluation on the same thread.</p>
 */
public final class CullingTrace {
    private static final ThreadLocal<CullingTrace> THREAD_LOCAL = ThreadLocal.withInitial(CullingTrace::new);

    private CullingDecision decision = CullingDecision.PASS;
    private String ruleId = "";
    private CullingKind kind = CullingKind.OTHER;

    private CullingTrace() {
    }

    /**
     * The current thread's reusable trace slot.
     */
    public static CullingTrace get() {
        return THREAD_LOCAL.get();
    }

    public CullingDecision decision() {
        return decision;
    }

    /**
     * {@code ""} when no rule fired, or {@code "fog-guard"} when the fog guard kept the section.
     */
    public String ruleId() {
        return ruleId;
    }

    public CullingKind kind() {
        return kind;
    }

    void set(CullingDecision decision, String ruleId, CullingKind kind) {
        this.decision = decision;
        this.ruleId = ruleId == null ? "" : ruleId;
        this.kind = kind == null ? CullingKind.OTHER : kind;
    }

    void setKeep(String ruleId) {
        set(CullingDecision.KEEP, ruleId, CullingKind.PROTECT);
    }
}
