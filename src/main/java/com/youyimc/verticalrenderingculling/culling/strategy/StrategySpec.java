package com.youyimc.verticalrenderingculling.culling.strategy;

import com.youyimc.verticalrenderingculling.culling.SectionBounds;
import com.youyimc.verticalrenderingculling.culling.trigger.YTrigger;

import java.util.Locale;

/**
 * One user-defined strategy: a trigger on the player's Y, an action, and the Y band it acts on.
 *
 * <p>The same two-part shape as the rule text users already know:</p>
 *
 * <pre>
 * when y&gt;=16 cull y&lt;0        ->  trigger {GE 16}, action CULL, target {LT 0}
 * when y&lt;-16 keep y&gt;0         ->  trigger {LT -16}, action KEEP, target {GT 0}
 * </pre>
 *
 * <p>Each strategy carries its own priority so the list can be reordered independently, and a
 * display name that never takes part in the rule evaluation.</p>
 *
 * <p>Serialised form, one per config line:</p>
 *
 * <pre>
 * priority|name|when y&gt;=16 cull y&lt;0
 * </pre>
 *
 * <p>A line that starts with {@code when} is the legacy format: it keeps the configured
 * default priority and gets an empty name, so existing configs keep working.</p>
 */
public record StrategySpec(
        int priority,
        String name,
        YTrigger.Comparison triggerComparison,
        double triggerValue,
        StrategyAction action,
        YTrigger.Comparison targetComparison,
        double targetValue
) {
    /** Separator between the three serialised fields. */
    public static final char FIELD_SEPARATOR = '|';

    /** Lowest Y the built-in editor offers for either condition. */
    public static final int MIN_EDITABLE_Y = -64;
    /** Highest Y the built-in editor offers for either condition. */
    public static final int MAX_EDITABLE_Y = 320;

    public StrategySpec {
        priority = Math.max(0, priority);
        name = name == null ? "" : name.replace(FIELD_SEPARATOR, ' ').trim();
        if (triggerComparison == null || targetComparison == null) {
            throw new IllegalArgumentException("Both comparisons are required");
        }
        if (action == null) {
            throw new IllegalArgumentException("Action is required");
        }
        if (!Double.isFinite(triggerValue) || !Double.isFinite(targetValue)) {
            throw new IllegalArgumentException("Y values must be finite");
        }
    }

    public static StrategySpec of(
            int priority,
            String name,
            YTrigger.Comparison triggerComparison,
            double triggerValue,
            StrategyAction action,
            YTrigger.Comparison targetComparison,
            double targetValue
    ) {
        return new StrategySpec(
                priority, name, triggerComparison, triggerValue, action, targetComparison, targetValue
        );
    }

    public YTrigger trigger() {
        return new YTrigger(triggerComparison, triggerValue);
    }

    /** Inclusive lower bound of the affected band, in blocks. */
    public int bandMinY() {
        return switch (targetComparison) {
            case LT -> Integer.MIN_VALUE;
            case LE -> plusOne(floor(targetValue));
            case EQ -> alignedSectionStart(targetValue);
            case GT -> plusOne(floor(targetValue));
            case GE -> ceil(targetValue);
        };
    }

    /**
     * Exclusive upper bound of the affected band, in blocks.
     *
     * <p>{@code y<0} keeps the section that straddles 0, so the only comparison that produces a
     * band narrower than the rest is {@code EQ}: naming a single Y selects the whole 16-block
     * section that contains it, because sections are the smallest unit the renderer can cull.</p>
     */
    public int bandMaxYExclusive() {
        return switch (targetComparison) {
            case LT -> ceil(targetValue);
            case LE -> plusOne(floor(targetValue));
            case EQ -> alignedSectionStart(targetValue) + SectionBounds.SECTION_SIZE;
            case GT -> Integer.MAX_VALUE;
            case GE -> Integer.MAX_VALUE;
        };
    }

    /** Start of the 16-block section that contains {@code value}. */
    private static int alignedSectionStart(double value) {
        int aligned = Math.floorDiv(floor(value), SectionBounds.SECTION_SIZE) * SectionBounds.SECTION_SIZE;
        return aligned;
    }

    /** The rule text without the priority/name prefix, e.g. {@code when y>=16 cull y<0}. */
    public String ruleText() {
        return "when y" + token(triggerComparison) + format(triggerValue)
                + " " + action.token()
                + " y" + token(targetComparison) + format(targetValue);
    }

    /** One config line: {@code priority|name|rule}. */
    public String serialize() {
        return priority + String.valueOf(FIELD_SEPARATOR) + name + FIELD_SEPARATOR + ruleText();
    }

    public StrategySpec withPriority(int newPriority) {
        return new StrategySpec(
                newPriority, name, triggerComparison, triggerValue, action, targetComparison, targetValue
        );
    }

    public StrategySpec withName(String newName) {
        return new StrategySpec(
                priority, newName, triggerComparison, triggerValue, action, targetComparison, targetValue
        );
    }

    /**
     * Parses either the prefixed format or the legacy bare rule text.
     *
     * @param defaultPriority priority used by the legacy format
     */
    public static StrategySpec parse(String line, int defaultPriority) {
        if (line == null) {
            throw new IllegalArgumentException("Strategy line must not be null");
        }
        String trimmed = line.trim();
        if (trimmed.isEmpty()) {
            throw new IllegalArgumentException("Strategy line must not be empty");
        }

        int firstSeparator = trimmed.indexOf(FIELD_SEPARATOR);
        if (firstSeparator < 0) {
            // Legacy: "when y>=16 cull y<0"
            return parseRuleText(defaultPriority, "", trimmed);
        }

        int secondSeparator = trimmed.indexOf(FIELD_SEPARATOR, firstSeparator + 1);
        if (secondSeparator < 0) {
            throw new IllegalArgumentException("Expected priority|name|rule");
        }
        String priorityText = trimmed.substring(0, firstSeparator).trim();
        String name = trimmed.substring(firstSeparator + 1, secondSeparator).trim();
        String ruleText = trimmed.substring(secondSeparator + 1).trim();

        int priority;
        try {
            priority = Integer.parseInt(priorityText);
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException("Invalid priority: " + priorityText);
        }
        return parseRuleText(priority, name, ruleText);
    }

    private static StrategySpec parseRuleText(int priority, String name, String ruleText) {
        String text = ruleText.trim();
        if (!text.regionMatches(true, 0, "when ", 0, 5)) {
            throw new IllegalArgumentException("Rule must start with 'when y<op><value>'");
        }
        String body = text.substring(5).trim();

        String actionToken = null;
        int actionIndex = -1;
        for (StrategyAction action : StrategyAction.values()) {
            int index = indexOfWord(body, action.token());
            if (index >= 0 && (actionIndex < 0 || index < actionIndex)) {
                actionIndex = index;
                actionToken = action.token();
            }
        }
        if (actionToken == null) {
            throw new IllegalArgumentException("Rule must contain 'cull' or 'keep'");
        }

        String triggerText = stripSeparator(body.substring(0, actionIndex));
        String targetText = body.substring(actionIndex + actionToken.length()).trim();

        TriggerParts trigger = TriggerParts.parse(triggerText);
        TriggerParts target = TriggerParts.parse(targetText);

        return new StrategySpec(
                priority,
                name,
                trigger.comparison,
                trigger.value,
                StrategyAction.parse(actionToken),
                target.comparison,
                target.value
        );
    }

    /**
     * Drops the optional {@code ->} or {@code :} separator the old rule syntax allowed between
     * the trigger and the action, e.g. {@code y>=16 -> cull y<0}.
     */
    private static String stripSeparator(String text) {
        String trimmed = text.trim();
        while (true) {
            if (trimmed.endsWith("->")) {
                trimmed = trimmed.substring(0, trimmed.length() - 2).trim();
            } else if (trimmed.endsWith(":")) {
                trimmed = trimmed.substring(0, trimmed.length() - 1).trim();
            } else {
                return trimmed;
            }
        }
    }

    /** Parses {@code y>=16} into a comparison and a value. */
    private record TriggerParts(YTrigger.Comparison comparison, double value) {        static TriggerParts parse(String text) {
            String trimmed = text.trim();
            if (trimmed.isEmpty() || trimmed.charAt(0) != 'y' && trimmed.charAt(0) != 'Y') {
                throw new IllegalArgumentException("Expected 'y<op><value>': " + text);
            }
            String rest = trimmed.substring(1).trim();
            // Longest operators first so ">=" is not read as ">".
            for (String token : new String[]{">=", "<=", "==", ">", "<", "="}) {
                if (rest.startsWith(token)) {
                    String numberText = rest.substring(token.length()).trim();
                    double value;
                    try {
                        value = Double.parseDouble(numberText);
                    } catch (NumberFormatException exception) {
                        throw new IllegalArgumentException("Invalid Y value: " + numberText);
                    }
                    return new TriggerParts(toComparison(token), value);
                }
            }
            throw new IllegalArgumentException("Unknown comparison in: " + text);
        }
    }

    private static YTrigger.Comparison toComparison(String token) {
        return switch (token) {
            case ">=" -> YTrigger.Comparison.GE;
            case "<=" -> YTrigger.Comparison.LE;
            case "==", "=" -> YTrigger.Comparison.EQ;
            case ">" -> YTrigger.Comparison.GT;
            case "<" -> YTrigger.Comparison.LT;
            default -> throw new IllegalArgumentException("Unknown comparison: " + token);
        };
    }

    public static String token(YTrigger.Comparison comparison) {
        return switch (comparison) {
            case GE -> ">=";
            case GT -> ">";
            case LE -> "<=";
            case LT -> "<";
            case EQ -> "=";
        };
    }

    private static int indexOfWord(String text, String word) {
        String lower = text.toLowerCase(Locale.ROOT);
        String needle = word.toLowerCase(Locale.ROOT);
        int index = lower.indexOf(needle);
        while (index >= 0) {
            boolean beforeOk = index == 0 || Character.isWhitespace(text.charAt(index - 1));
            int after = index + needle.length();
            boolean afterOk = after >= text.length() || Character.isWhitespace(text.charAt(after));
            if (beforeOk && afterOk) {
                return index;
            }
            index = lower.indexOf(needle, index + 1);
        }
        return -1;
    }

    private static int floor(double value) {
        if (value <= Integer.MIN_VALUE) {
            return Integer.MIN_VALUE;
        }
        if (value >= Integer.MAX_VALUE) {
            return Integer.MAX_VALUE;
        }
        return (int) Math.floor(value);
    }

    private static int ceil(double value) {
        if (value <= Integer.MIN_VALUE) {
            return Integer.MIN_VALUE;
        }
        if (value >= Integer.MAX_VALUE) {
            return Integer.MAX_VALUE;
        }
        return (int) Math.ceil(value);
    }

    private static int plusOne(int value) {
        return value == Integer.MAX_VALUE ? Integer.MAX_VALUE : value + 1;
    }

    /** Formats a Y value the way the rule text spells it: integers without a decimal point. */
    public static String format(double value) {
        if (value == Math.rint(value) && Math.abs(value) < 1.0E15) {
            return Long.toString((long) value);
        }
        return String.format(Locale.ROOT, "%.3f", value);
    }
}
