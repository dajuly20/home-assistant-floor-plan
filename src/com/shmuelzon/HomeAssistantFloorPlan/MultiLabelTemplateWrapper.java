package com.shmuelzon.HomeAssistantFloorPlan;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import javax.vecmath.Point2d;

/**
 * Fork feature "MultiLabelTemplateWrapper": several entities in one oval.
 *
 * A label marker can name "Additional entities" (comma-separated "entity_id" or
 * "entity_id|attribute" tokens, e.g. temperature + humidity). Instead of separate circles
 * they are rendered as one pill: the first state-label carries the background, the others
 * are stacked transparently below it, one value per line.
 *
 * Each Entity owns one instance (per-marker setting "additionalEntities"); the oval YAML
 * builder is shared with DeviceMarker. Kept out of Entity so upstream merges of Entity.java
 * don't collide with it.
 */
public class MultiLabelTemplateWrapper {
    private static final String SETTING_NAME_ADDITIONAL_ENTITIES = "additionalEntities";
    private static final double ADDITIONAL_ENTITY_LINE_SPACING_PERCENT = 3.0;

    private final Settings settings;
    private final String name;
    private String additionalEntities;

    public MultiLabelTemplateWrapper(Settings settings, String name, String defaultAdditionalEntities) {
        this.settings = settings;
        this.name = name;
        additionalEntities = settings.get(name + "." + SETTING_NAME_ADDITIONAL_ENTITIES, defaultAdditionalEntities);
    }

    public String getAdditionalEntities() {
        return additionalEntities;
    }

    public void setAdditionalEntities(String additionalEntities) {
        this.additionalEntities = additionalEntities;
        settings.set(name + "." + SETTING_NAME_ADDITIONAL_ENTITIES, additionalEntities.isEmpty() ? null : additionalEntities);
    }

    public boolean isAdditionalEntitiesModified() {
        return settings.get(name + "." + SETTING_NAME_ADDITIONAL_ENTITIES) != null;
    }

    public void resetToDefaults() {
        settings.set(name + "." + SETTING_NAME_ADDITIONAL_ENTITIES, null);
    }

    /* True when the marker is a label with additional entities, i.e. rendered as one oval. */
    public boolean isCombinedIntoOneOval(boolean isLabel) {
        return isLabel && additionalEntities != null && !additionalEntities.trim().isEmpty();
    }

    /* The oval's lines as [entityId, attribute]: the marker itself first, then the additional entities.
     * The Attribute field may itself be an "entity_id|attribute" token (e.g. pointing
     * at a template helper) to source the primary line's value from a different entity
     * than this marker's own, while tap/hold actions and the display condition
     * still apply to this marker's own entity. */
    public List<String[]> getOvalLines(String attribute) {
        List<String[]> lines = new ArrayList<>();
        lines.add(attribute.contains("|") ? parseEntityTokens(attribute).get(0) : new String[] {name, attribute});
        lines.addAll(parseEntityTokens(additionalEntities));
        return lines;
    }

    /* Parses a comma-separated list of "entity_id" or "entity_id|attribute" tokens. */
    public static List<String[]> parseEntityTokens(String csv) {
        List<String[]> tokens = new ArrayList<>();
        if (csv == null)
            return tokens;
        for (String token : csv.split(",")) {
            token = token.trim();
            if (token.isEmpty())
                continue;
            String entityId = token;
            String attr = "";
            int separatorIndex = token.indexOf('|');
            if (separatorIndex >= 0) {
                entityId = token.substring(0, separatorIndex).trim();
                attr = token.substring(separatorIndex + 1).trim();
            }
            if (!entityId.isEmpty())
                tokens.add(new String[] {entityId, attr});
        }
        return tokens;
    }

    /* Renders one or more entities as a single visual oval: the first state-label carries the
     * background pill (with extra bottom padding to cover the stacked lines), the rest sit
     * transparently below it, one value per line. lines entries are [entityId, attribute].
     * The *ActionYaml arguments are the marker's already rendered tap/double-tap/hold actions. */
    public static String buildOvalYaml(List<String[]> lines, String title, Point2d position, String backgroundColor,
            int opacity, int scale, String tapActionYaml, String doubleTapActionYaml, String holdActionYaml) {
        /* The extra lines are offset vertically by a fixed % of the render's height
         * (ADDITIONAL_ENTITY_LINE_SPACING_PERCENT), which scales with render resolution,
         * while this padding scales with the (usually small) dashboard font size via em -
         * the two don't scale together, so on a high-resolution render a modest em value
         * leaves the pill short of the last line(s). Padding generously to cover 2-3 stacked
         * lines at typical resolutions; fine-tune scale/position per marker if still short. */
        int extraLines = lines.size() - 1;
        double pillBottomPaddingEm = 0.3 + extraLines * 4.0;

        StringBuilder result = new StringBuilder();
        for (int i = 0; i < lines.size(); i++) {
            String entityId = lines.get(i)[0];
            String lineAttribute = lines.get(i)[1];
            String attributeYaml = (lineAttribute == null || lineAttribute.isEmpty()) ?
                "" : String.format("    attribute: %s\n", lineAttribute);
            boolean isPrimary = i == 0;
            String pillYaml = isPrimary ?
                String.format(Locale.US,
                    "      border-radius: 16px\n" +
                    "      padding: 3px 10px %.2fem\n" +
                    "      background-color: %s\n", pillBottomPaddingEm, backgroundColor) :
                "      background-color: transparent\n";

            result.append(String.format(Locale.US,
                "  - type: state-label\n" +
                "    entity: %s\n" +
                "    title: %s\n" +
                "%s" +
                "    style:\n" +
                "      top: %.2f%%\n" +
                "      left: %.2f%%\n" +
                "      text-align: center\n" +
                "      white-space: nowrap\n" +
                "      line-height: 1.4\n" +
                "%s" +
                "      opacity: %d%%\n" +
                "      transform: translate(-50%%, -50%%) scale(%d%%)\n" +
                "    tap_action:\n" +
                "      action: %s\n" +
                "    double_tap_action:\n" +
                "      action: %s\n" +
                "    hold_action:\n" +
                "      action: %s\n",
                entityId, isPrimary ? title : entityId, attributeYaml,
                position.y + i * ADDITIONAL_ENTITY_LINE_SPACING_PERCENT, position.x, pillYaml,
                opacity, scale,
                tapActionYaml, doubleTapActionYaml, holdActionYaml));
        }
        return result.toString();
    }
}
