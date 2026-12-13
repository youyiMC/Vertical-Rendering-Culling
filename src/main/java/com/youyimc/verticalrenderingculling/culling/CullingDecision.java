package com.youyimc.verticalrenderingculling.culling;

/**
 * A rule's opinion about one section. {@link #PASS} means "no opinion"; {@link #KEEP}
 * can protect a section from a lower-priority cull rule.
 */
public enum CullingDecision {
    PASS,
    CULL,
    KEEP
}
