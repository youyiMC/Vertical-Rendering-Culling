package com.youyimc.verticalrenderingculling.culling.strategy;

/**
 * What a strategy does with the Y band it matches.
 */
public enum StrategyAction {
    /** Remove the band from the visible set. */
    CULL("cull", "verticalrenderingculling.strategy.action.cull"),
    /** Keep the band visible even if another rule would cull it. */
    KEEP("keep", "verticalrenderingculling.strategy.action.keep");

    private final String token;
    private final String translationKey;

    StrategyAction(String token, String translationKey) {
        this.token = token;
        this.translationKey = translationKey;
    }

    /** The word used in the rule text, e.g. {@code when y>=16 cull y<0}. */
    public String token() {
        return token;
    }

    public String translationKey() {
        return translationKey;
    }

    public static StrategyAction parse(String raw) {
        if (raw == null) {
            throw new IllegalArgumentException("Action must not be null");
        }
        String trimmed = raw.trim();
        for (StrategyAction action : values()) {
            if (action.token.equalsIgnoreCase(trimmed) || action.name().equalsIgnoreCase(trimmed)) {
                return action;
            }
        }
        throw new IllegalArgumentException("Unsupported action: " + raw);
    }

    public static boolean isValid(String raw) {
        try {
            parse(raw);
            return true;
        } catch (RuntimeException exception) {
            return false;
        }
    }
}
