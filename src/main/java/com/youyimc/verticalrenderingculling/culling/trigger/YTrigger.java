package com.youyimc.verticalrenderingculling.culling.trigger;

import java.util.Locale;

/**
 * Simple Y comparison such as {@code y>=16} or {@code y<-16}.
 */
public final class YTrigger implements Trigger {
    public enum Comparison {
        GE(">="),
        GT(">"),
        LE("<="),
        LT("<"),
        EQ("==");

        private final String token;

        Comparison(String token) {
            this.token = token;
        }

        public static Comparison parse(String token) {
            return switch (token) {
                case ">=" -> GE;
                case ">" -> GT;
                case "<=" -> LE;
                case "<" -> LT;
                case "==" -> EQ;
                default -> throw new IllegalArgumentException("Unsupported comparison: " + token);
            };
        }
    }

    private final Comparison comparison;
    private final double threshold;

    public YTrigger(Comparison comparison, double threshold) {
        if (!Double.isFinite(threshold)) {
            throw new IllegalArgumentException("Y threshold must be finite");
        }
        this.comparison = comparison;
        this.threshold = threshold;
    }

    public double threshold() {
        return threshold;
    }

    public Comparison comparison() {
        return comparison;
    }

    @Override
    public boolean isActive(double playerY) {
        return switch (comparison) {
            case GE -> playerY >= threshold;
            case GT -> playerY > threshold;
            case LE -> playerY <= threshold;
            case LT -> playerY < threshold;
            case EQ -> Double.compare(playerY, threshold) == 0;
        };
    }

    /**
     * Equality has no single crossing direction, so it reports no boundary and stays out of
     * the preload path.
     */
    @Override
    public double boundaryY() {
        return comparison == Comparison.EQ ? Double.NaN : threshold;
    }

    @Override
    public String describe() {
        return "y" + comparison.token + format(threshold);
    }

    private static String format(double value) {
        if (value == Math.rint(value) && Math.abs(value) < 1.0E15) {
            return Long.toString((long) value);
        }
        return String.format(Locale.ROOT, "%.3f", value);
    }
}
