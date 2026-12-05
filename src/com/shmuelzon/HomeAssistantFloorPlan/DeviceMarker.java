package com.shmuelzon.HomeAssistantFloorPlan;

import java.util.List;

/**
 * Fork feature "DeviceMarker": device.* markers.
 *
 * A piece of furniture named "device.<device name or id>" stands for a whole Home Assistant
 * device. The user picks which of the device's entities to show ("selectedEntities", loaded
 * from HA via "Load from HA"), and they are rendered as one oval (see
 * MultiLabelTemplateWrapper), with the first selected entity driving the display condition.
 *
 * Each Entity owns one instance; the HA calls live in HaApiClient, the "Load from HA"
 * button in EntityOptionsPanel. Kept out of Entity and Controller so upstream merges of
 * those files don't collide with it.
 */
public class DeviceMarker {
    public static final String PREFIX = "device.";
    private static final String SETTING_NAME_SELECTED_ENTITIES = "selectedEntities";

    private final Settings settings;
    private final String name;
    private String selectedEntities;

    public DeviceMarker(Settings settings, String name) {
        this.settings = settings;
        this.name = name;
        selectedEntities = settings.get(name + "." + SETTING_NAME_SELECTED_ENTITIES, "");
    }

    /* Hook for Controller.isHomeAssistantEntity(): device.* furniture names are markers too. */
    public static boolean isDeviceName(String name) {
        return name != null && name.startsWith(PREFIX);
    }

    public boolean isDeviceGroup() {
        return isDeviceName(name);
    }

    public String getDeviceReference() {
        return isDeviceGroup() ? name.substring(PREFIX.length()) : "";
    }

    public String getSelectedEntities() {
        return selectedEntities;
    }

    public void setSelectedEntities(String selectedEntities) {
        this.selectedEntities = selectedEntities;
        settings.set(name + "." + SETTING_NAME_SELECTED_ENTITIES, selectedEntities.isEmpty() ? null : selectedEntities);
    }

    public boolean isSelectedEntitiesModified() {
        return settings.get(name + "." + SETTING_NAME_SELECTED_ENTITIES) != null;
    }

    public void resetToDefaults() {
        settings.set(name + "." + SETTING_NAME_SELECTED_ENTITIES, null);
    }

    /* The oval's lines as [entityId, attribute], one per selected entity (may be empty). */
    public List<String[]> getOvalLines() {
        return MultiLabelTemplateWrapper.parseEntityTokens(selectedEntities);
    }
}
