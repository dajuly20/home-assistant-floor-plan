package com.shmuelzon.HomeAssistantFloorPlan;

import java.beans.PropertyChangeListener;
import java.beans.PropertyChangeSupport;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import javax.media.j3d.BoundingBox;
import javax.media.j3d.BranchGroup;
import javax.media.j3d.Node;
import javax.media.j3d.Group;
import javax.media.j3d.Transform3D;
import javax.media.j3d.TransformGroup;
import javax.vecmath.Point2d;
import javax.vecmath.Point3d;
import javax.vecmath.Point3f;
import javax.vecmath.Matrix4f;
import javax.vecmath.Vector2d;
import javax.vecmath.Vector3f;

import com.eteks.sweethome3d.j3d.HomePieceOfFurniture3D;
import com.eteks.sweethome3d.j3d.ModelManager;
import com.eteks.sweethome3d.model.CatalogPieceOfFurniture;
import com.eteks.sweethome3d.model.HomeDoorOrWindow;
import com.eteks.sweethome3d.model.HomeLight;
import com.eteks.sweethome3d.model.HomePieceOfFurniture;
import com.eteks.sweethome3d.model.Transformation;


public class Entity implements Comparable<Entity> {
    public enum Property {ALWAYS_ON, OPEN_FURNITURE_CONDITION, DISPLAY_FURNITURE_CONDITION, IS_RGB, POSITION, SCALE}
    public enum DisplayType {BADGE, ICON, LABEL}
    public enum DisplayCondition {ALWAYS, NEVER, AVAILABLE, WHEN_ON, WHEN_OFF}
    public enum Action {MORE_INFO, NAVIGATE, NONE, TOGGLE}
    public enum DisplayFurnitureCondition {ALWAYS, STATE_EQUALS, STATE_NOT_EQUALS}
    public enum OpenFurnitureCondition {ALWAYS, STATE_EQUALS, STATE_NOT_EQUALS}

    private static final String SETTING_NAME_DISPLAY_TYPE = "displayType";
    private static final String SETTING_NAME_ICON_OVERRIDE = "iconOverride";
    private static final String SETTING_NAME_ATTRIBUTE = "attribute";
    private static final String SETTING_NAME_ADDITIONAL_ENTITIES = "additionalEntities";
    private static final String SETTING_NAME_SELECTED_ENTITIES = "selectedEntities";
    private static final String SETTING_NAME_DISPLAY_CONDITION = "displayCondition";
    private static final String SETTING_NAME_TAP_ACTION = "tapAction";
    private static final String SETTING_NAME_TAP_ACTION_VALUE = "tapActionValue";
    private static final String SETTING_NAME_DOUBLE_TAP_ACTION = "doubleTapAction";
    private static final String SETTING_NAME_DOUBLE_TAP_ACTION_VALUE = "doubleTapActionValue";
    private static final String SETTING_NAME_HOLD_ACTION = "holdAction";
    private static final String SETTING_NAME_HOLD_ACTION_VALUE = "holdActionValue";
    private static final String SETTING_NAME_ALWAYS_ON = "alwaysOn";
    private static final String SETTING_NAME_IS_RGB = "isRgb";
    private static final String SETTING_NAME_LEFT_POSITION = "leftPosition";
    private static final String SETTING_NAME_TOP_POSITION = "topPosition";
    private static final String SETTING_NAME_OPACITY = "opacity";
    private static final String SETTING_NAME_SCALE = "scale";
    private static final String SETTING_NAME_BACKGROUND_COLOR = "backgroundColor";
    private static final String SETTING_NAME_ACTIVE_COLOR = "activeColor";
    private static final String SETTING_NAME_ACTIVE_COLOR_DEVICE_CLASS = "activeColorDeviceClass";
    private static final String SETTING_NAME_DISPLAY_FURNITURE_CONDITION = "displayFurnitureCondition";
    private static final String SETTING_NAME_DISPLAY_FURNITURE_CONDITION_VALUE = "displayFurnitureConditionValue";
    private static final String SETTING_NAME_OPEN_FURNITURE_CONDITION = "openFurnitureCondition";
    private static final String SETTING_NAME_OPEN_FURNITURE_CONDITION_VALUE = "openFurnitureConditionValue";
    private static final double ADDITIONAL_ENTITY_LINE_SPACING_PERCENT = 3.0;

    private List<? extends HomePieceOfFurniture> piecesOfFurniture;
    private String id;
    private String name;
    private Point2d position;
    private int opacity;
    private int scale;
    private String backgroundColor;
    private String activeColor;
    private String activeColorDeviceClass;
    private DisplayType displayType;
    private String iconOverride;
    private String attribute;
    private String additionalEntities;
    private String selectedEntities;
    private DisplayCondition displayCondition;
    private Action tapAction;
    private String tapActionValue;
    private Action doubleTapAction;
    private String doubleTapActionValue;
    private Action holdAction;
    private String holdActionValue;
    private String title;
    private boolean isLight;
    private boolean alwaysOn;
    private boolean isRgb;
    private DisplayFurnitureCondition displayFurnitureCondition;
    private String displayFurnitureConditionValue;
    private OpenFurnitureCondition openFurnitureCondition;
    private String openFurnitureConditionValue;
    private Map<HomeLight, Float> initialPower;
    private boolean isDoorOrWindow;
    /* Catalog models whose geometry is already open: undoing transformations can't close them */
    private static final java.util.Set<String> OPEN_MODELLED_CATALOG_IDS =
        new java.util.HashSet<>(java.util.Arrays.asList("eTeks#openDoor"));
    private Map<HomePieceOfFurniture, Point3f> initialLocation;
    private Map<HomePieceOfFurniture, Point3f> initialSize;
    private Map<HomePieceOfFurniture, Transformation[] > initialTransformations;
    /* True while setDoorOrWindowState(false) has replaced the pieces' transformations for a
     * render scene; the live pieces then don't show the user's original state any more. */
    private boolean closedForRender;

    private Settings settings;
    private boolean isUserDefinedPosition;
    private PropertyChangeSupport propertyChangeSupport;

    public Entity(Settings settings, List<? extends HomePieceOfFurniture> piecesOfFurniture) {
        this.settings = settings;
        this.piecesOfFurniture = piecesOfFurniture;
        propertyChangeSupport = new PropertyChangeSupport(this);
        initialPower = new HashMap<>();
        initialLocation = new HashMap<>();
        initialSize = new HashMap<>();
        initialTransformations = new HashMap<>();

        loadDefaultAttributes();
    }

    public void move(Vector2d direction) {
        if (isUserDefinedPosition)
            return;
        position.add(direction);
    }

    public String getId() {
        return id;
    }

    public String getName() {
        return piecesOfFurniture.get(0).getName();
    }

    public List<? extends HomePieceOfFurniture> getPiecesOfFurniture() {
        return piecesOfFurniture;
    }

    public String getTitle() {
        return title;
    }

    public boolean getIsLight() {
        return isLight;
    }

    public boolean getIsDoorOrWindow() {
        return isDoorOrWindow;
    }

    public DisplayType getDisplayType() {
        return displayType;
    }

    public void setDisplayType(DisplayType displayType) {
        this.displayType = displayType;
        settings.set(name + "." + SETTING_NAME_DISPLAY_TYPE, displayType.name());
    }

    public boolean isDisplayTypeModified() {
        return settings.get(name + "." + SETTING_NAME_DISPLAY_TYPE) != null;
    }

    public String getIconOverride() {
        return iconOverride;
    }

    public void setIconOverride(String iconOverride) {
        this.iconOverride = iconOverride;
        settings.set(name + "." + SETTING_NAME_ICON_OVERRIDE, iconOverride.isEmpty() ? null : iconOverride);
    }

    public boolean isIconOverrideModified() {
        return settings.get(name + "." + SETTING_NAME_ICON_OVERRIDE) != null;
    }

    public String getAttribute() {
        return attribute;
    }

    public void setAttribute(String attribute) {
        this.attribute = attribute;
        settings.set(name + "." + SETTING_NAME_ATTRIBUTE, attribute.isEmpty() ? null : attribute);
    }

    public boolean isAttributeModified() {
        return settings.get(name + "." + SETTING_NAME_ATTRIBUTE) != null;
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

    public boolean isDeviceGroup() {
        return name != null && name.startsWith("device.");
    }

    public String getDeviceReference() {
        return isDeviceGroup() ? name.substring("device.".length()) : "";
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

    /* A device group has no state of its own: without entity ids in the Entities field
     * (typed or via "Load from HA") it renders nothing, so the UI and YAML flag it. */
    public boolean isDeviceGroupWithoutEntities() {
        return isDeviceGroup() && parseEntityTokens(selectedEntities).isEmpty();
    }

    public DisplayCondition getDisplayCondition() {
        return displayCondition;
    }

    public void setDisplayCondition(DisplayCondition displayCondition) {
        this.displayCondition = displayCondition;
        settings.set(name + "." + SETTING_NAME_DISPLAY_CONDITION, displayCondition.name());
    }

    public boolean isDisplayConditionModified() {
        return settings.get(name + "." + SETTING_NAME_DISPLAY_CONDITION) != null;
    }

    public Action getTapAction() {
        return tapAction;
    }

    public void setTapAction(Action tapAction) {
        this.tapAction = tapAction;
        settings.set(name + "." + SETTING_NAME_TAP_ACTION, tapAction.name());
    }

    public boolean isTapActionModified() {
        return settings.get(name + "." + SETTING_NAME_TAP_ACTION) != null;
    }

    public String getTapActionValue() {
        return tapActionValue;
    }

    public void setTapActionValue(String tapActionValue) {
        this.tapActionValue = tapActionValue;
        settings.set(name + "." + SETTING_NAME_TAP_ACTION_VALUE, tapActionValue);
    }

    public boolean isTapActionValueModified() {
        return settings.get(name + "." + SETTING_NAME_TAP_ACTION_VALUE) != null;
    }

    public Action getDoubleTapAction() {
        return doubleTapAction;
    }

    public void setDoubleTapAction(Action doubleTapAction) {
        this.doubleTapAction = doubleTapAction;
        settings.set(name + "." + SETTING_NAME_DOUBLE_TAP_ACTION, doubleTapAction.name());
    }

    public boolean isDoubleTapActionModified() {
        return settings.get(name + "." + SETTING_NAME_DOUBLE_TAP_ACTION) != null;
    }

    public String getDoubleTapActionValue() {
        return doubleTapActionValue;
    }

    public void setDoubleTapActionValue(String doubleTapActionValue) {
        this.doubleTapActionValue = doubleTapActionValue;
        settings.set(name + "." + SETTING_NAME_DOUBLE_TAP_ACTION_VALUE, doubleTapActionValue);
    }

    public boolean isDoubleTapActionValueModified() {
        return settings.get(name + "." + SETTING_NAME_DOUBLE_TAP_ACTION_VALUE) != null;
    }

    public Action getHoldAction() {
        return holdAction;
    }

    public void setHoldAction(Action holdAction) {
        this.holdAction = holdAction;
        settings.set(name + "." + SETTING_NAME_HOLD_ACTION, holdAction.name());
    }

    public boolean isHoldActionModified() {
        return settings.get(name + "." + SETTING_NAME_HOLD_ACTION) != null;
    }

    public String getHoldActionValue() {
        return holdActionValue;
    }

    public void setHoldActionValue(String holdActionValue) {
        this.holdActionValue = holdActionValue;
        settings.set(name + "." + SETTING_NAME_HOLD_ACTION_VALUE, holdActionValue);
    }

    public boolean isHoldActionValueModified() {
        return settings.get(name + "." + SETTING_NAME_HOLD_ACTION_VALUE) != null;
    }

    public boolean getAlwaysOn() {
        return alwaysOn;
    }

    public void setAlwaysOn(boolean alwaysOn) {
        boolean oldAlwaysOn = this.alwaysOn;
        this.alwaysOn = alwaysOn;
        settings.setBoolean(name + "." + SETTING_NAME_ALWAYS_ON, alwaysOn);
        propertyChangeSupport.firePropertyChange(Property.ALWAYS_ON.name(), oldAlwaysOn, alwaysOn);
    }

    public boolean isAlwaysOnModified() {
        return settings.get(name + "." + SETTING_NAME_ALWAYS_ON) != null;
    }

    public boolean getIsRgb() {
        return isRgb;
    }

    public void setIsRgb(boolean isRgb) {
        boolean oldIsRgb = this.isRgb;
        this.isRgb = isRgb;
        settings.setBoolean(name + "." + SETTING_NAME_IS_RGB, isRgb);
        propertyChangeSupport.firePropertyChange(Property.IS_RGB.name(), oldIsRgb, isRgb);
    }

    public boolean isIsRgbModified() {
        return settings.get(name + "." + SETTING_NAME_IS_RGB) != null;
    }

    public DisplayFurnitureCondition getDisplayFurnitureCondition() {
        return displayFurnitureCondition;
    }

    public void setDisplayFurnitureCondition(DisplayFurnitureCondition displayFurnitureCondition) {
        DisplayFurnitureCondition olddisplayFurnitureCondition = this.displayFurnitureCondition;
        this.displayFurnitureCondition = displayFurnitureCondition;
        settings.set(name + "." + SETTING_NAME_DISPLAY_FURNITURE_CONDITION, displayFurnitureCondition.name());
        propertyChangeSupport.firePropertyChange(Property.DISPLAY_FURNITURE_CONDITION.name(), olddisplayFurnitureCondition, displayFurnitureCondition);
    }

    public boolean isDisplayFurnitureConditionModified() {
        return settings.get(name + "." + SETTING_NAME_DISPLAY_FURNITURE_CONDITION) != null;
    }

    public String getDisplayFurnitureConditionValue() {
        return displayFurnitureConditionValue;
    }

    public void setDisplayFurnitureConditionValue(String displayFurnitureConditionValue) {
        this.displayFurnitureConditionValue = displayFurnitureConditionValue;
        settings.set(name + "." + SETTING_NAME_DISPLAY_FURNITURE_CONDITION_VALUE, displayFurnitureConditionValue);
    }

    public boolean isDisplayFurnitureConditionValueModified() {
        return settings.get(name + "." + SETTING_NAME_DISPLAY_FURNITURE_CONDITION_VALUE) != null;
    }

    public OpenFurnitureCondition getOpenFurnitureCondition() {
        return openFurnitureCondition;
    }

    public void setOpenFurnitureCondition(OpenFurnitureCondition openFurnitureCondition) {
        OpenFurnitureCondition oldOpenFurnitureCondition = this.openFurnitureCondition;
        this.openFurnitureCondition = openFurnitureCondition;
        settings.set(name + "." + SETTING_NAME_OPEN_FURNITURE_CONDITION, openFurnitureCondition.name());
        propertyChangeSupport.firePropertyChange(Property.OPEN_FURNITURE_CONDITION.name(), oldOpenFurnitureCondition, openFurnitureCondition);
    }

    public boolean isOpenFurnitureConditionModified() {
        return settings.get(name + "." + SETTING_NAME_OPEN_FURNITURE_CONDITION) != null;
    }

    public String getOpenFurnitureConditionValue() {
        return openFurnitureConditionValue;
    }

    public void setOpenFurnitureConditionValue(String openFurnitureConditionValue) {
        this.openFurnitureConditionValue = openFurnitureConditionValue;
        settings.set(name + "." + SETTING_NAME_OPEN_FURNITURE_CONDITION_VALUE, openFurnitureConditionValue);
    }

    public boolean isOpenFurnitureConditionValueModified() {
        return settings.get(name + "." + SETTING_NAME_OPEN_FURNITURE_CONDITION_VALUE) != null;
    }

    public Point2d getPosition() {
        return new Point2d(position);
    }

    public void setPosition(Point2d position, boolean savePersistent) {
        if (isUserDefinedPosition && !savePersistent)
            return;

        Point2d oldPosition = getPosition();
        this.position = new Point2d(position);

        if (!savePersistent)
            return;

        settings.setDouble(name + "." + SETTING_NAME_LEFT_POSITION, position.x);
        settings.setDouble(name + "." + SETTING_NAME_TOP_POSITION, position.y);
        isUserDefinedPosition = true;
        propertyChangeSupport.firePropertyChange(Property.POSITION.name(), oldPosition, position);
    }

    public boolean isPositionModified() {
        return settings.get(name + "." + SETTING_NAME_LEFT_POSITION) != null;
    }

    public int getOpacity() {
        return opacity;
    }

    public void setOpacity(int opacity) {
        this.opacity = opacity;
        settings.setInteger(name + "." + SETTING_NAME_OPACITY, opacity);
    }

    public boolean isOpacityModified() {
        return settings.get(name + "." + SETTING_NAME_OPACITY) != null;
    }

    public int getScale() {
        return scale;
    }

    public void setScale(int scale) {
        int oldScale = this.scale;
        this.scale = scale;
        settings.setInteger(name + "." + SETTING_NAME_SCALE, scale);
        propertyChangeSupport.firePropertyChange(Property.SCALE.name(), oldScale, scale);
    }

    public boolean isScaleModified() {
        return settings.get(name + "." + SETTING_NAME_SCALE) != null;
    }

    public String getBackgrounColor() {
        return backgroundColor;
    }

    public void setBackgrounColor(String backgroundColor) {
        this.backgroundColor = backgroundColor;
        settings.set(name + "." + SETTING_NAME_BACKGROUND_COLOR, backgroundColor);
    }

    public boolean isBackgroundColorModified() {
        return settings.get(name + "." + SETTING_NAME_BACKGROUND_COLOR) != null;
    }

    public String getActiveColor() {
        return activeColor;
    }

    public void setActiveColor(String activeColor) {
        this.activeColor = activeColor;
        settings.set(name + "." + SETTING_NAME_ACTIVE_COLOR, activeColor.isEmpty() ? null : activeColor);
    }

    public boolean isActiveColorModified() {
        return settings.get(name + "." + SETTING_NAME_ACTIVE_COLOR) != null;
    }

    public String getActiveColorDeviceClass() {
        return activeColorDeviceClass;
    }

    public void setActiveColorDeviceClass(String activeColorDeviceClass) {
        this.activeColorDeviceClass = activeColorDeviceClass;
        settings.set(name + "." + SETTING_NAME_ACTIVE_COLOR_DEVICE_CLASS, activeColorDeviceClass.isEmpty() ? null : activeColorDeviceClass);
    }

    public boolean isActiveColorDeviceClassModified() {
        return settings.get(name + "." + SETTING_NAME_ACTIVE_COLOR_DEVICE_CLASS) != null;
    }

    public void resetToDefaults() {
        boolean oldAlwaysOn = alwaysOn;
        boolean oldIsRgb = isRgb;
        Point2d oldPosition = getPosition();
        int oldScale = scale;

        settings.set(name + "." + SETTING_NAME_DISPLAY_TYPE, null);
        settings.set(name + "." + SETTING_NAME_ICON_OVERRIDE, null);
        settings.set(name + "." + SETTING_NAME_ATTRIBUTE, null);
        settings.set(name + "." + SETTING_NAME_ADDITIONAL_ENTITIES, null);
        settings.set(name + "." + SETTING_NAME_SELECTED_ENTITIES, null);
        settings.set(name + "." + SETTING_NAME_DISPLAY_CONDITION, null);
        settings.set(name + "." + SETTING_NAME_TAP_ACTION, null);
        settings.set(name + "." + SETTING_NAME_TAP_ACTION_VALUE, null);
        settings.set(name + "." + SETTING_NAME_DOUBLE_TAP_ACTION, null);
        settings.set(name + "." + SETTING_NAME_DOUBLE_TAP_ACTION_VALUE, null);
        settings.set(name + "." + SETTING_NAME_HOLD_ACTION, null);
        settings.set(name + "." + SETTING_NAME_HOLD_ACTION_VALUE, null);
        settings.set(name + "." + SETTING_NAME_ALWAYS_ON, null);
        settings.set(name + "." + SETTING_NAME_IS_RGB, null);
        settings.set(name + "." + SETTING_NAME_LEFT_POSITION, null);
        settings.set(name + "." + SETTING_NAME_TOP_POSITION, null);
        settings.set(name + "." + SETTING_NAME_OPACITY, null);
        settings.set(name + "." + SETTING_NAME_SCALE, null);
        settings.set(name + "." + SETTING_NAME_BACKGROUND_COLOR, null);
        settings.set(name + "." + SETTING_NAME_ACTIVE_COLOR, null);
        settings.set(name + "." + SETTING_NAME_ACTIVE_COLOR_DEVICE_CLASS, null);
        settings.set(name + "." + SETTING_NAME_DISPLAY_FURNITURE_CONDITION, null);
        settings.set(name + "." + SETTING_NAME_DISPLAY_FURNITURE_CONDITION_VALUE, null);
        settings.set(name + "." + SETTING_NAME_OPEN_FURNITURE_CONDITION, null);
        settings.set(name + "." + SETTING_NAME_OPEN_FURNITURE_CONDITION_VALUE, null);
        loadDefaultAttributes();

        propertyChangeSupport.firePropertyChange(Property.ALWAYS_ON.name(), oldAlwaysOn, alwaysOn);
        propertyChangeSupport.firePropertyChange(Property.IS_RGB.name(), oldIsRgb, isRgb);
        propertyChangeSupport.firePropertyChange(Property.POSITION.name(), oldPosition, position);
        propertyChangeSupport.firePropertyChange(Property.SCALE.name(), oldScale, scale);
    }

    public void setLightPower(boolean on) {
        if (!isLight)
            return;

        for (Map.Entry<HomeLight, Float> entry : initialPower.entrySet())
            entry.getKey().setPower(on ? entry.getValue() : 0);
    }

    /**
     * True when this door/window can be rendered closed: the plugin closes it by
     * undoing the piece's 3D-model transformations (leaf opened on its hinge in
     * SH3D via "Modify 3D model"). Without transformations, or with a model that
     * is modelled open (catalog "Open door"), open and closed renders are identical.
     */
    public boolean canBeClosed() {
        if (!isDoorOrWindow)
            return false;
        for (HomePieceOfFurniture piece : piecesOfFurniture) {
            if (OPEN_MODELLED_CATALOG_IDS.contains(piece.getCatalogId()))
                return false;
        }
        for (HomePieceOfFurniture piece : piecesOfFurniture) {
            /* Live state (the user may have edited the model since the dialog opened), except while
             * this plugin has closed the piece for a render: then judge the saved original state. */
            Transformation [] transformations = closedForRender
                ? initialTransformations.get(piece) : piece.getModelTransformations();
            if (transformations != null && transformations.length > 0)
                return true;
        }
        return false;
    }

    public boolean isClosedForRender() {
        return closedForRender;
    }

    public void setDoorOrWindowState(boolean open) {
        if (!isDoorOrWindow)
            return;

        if (!open) {
            /* Already closed by a previous scene */
            if (closedForRender)
                return;
            /* Pieces are in the user's state right now: take it as the original to restore */
            saveInitialDoorOrWindowState();
            closedForRender = true;
            for (HomePieceOfFurniture piece : initialTransformations.keySet())
                closeDoorOrWindow(piece);
            return;
        }

        /* Not closed by us: the live pieces already are the original, nothing to restore */
        if (!closedForRender)
            return;

        for (HomePieceOfFurniture piece : initialTransformations.keySet()) {
            piece.setX(initialLocation.get(piece).getX());
            piece.setY(initialLocation.get(piece).getY());
            piece.setElevation(initialLocation.get(piece).getZ());

            piece.setWidth(initialSize.get(piece).getX());
            piece.setDepth(initialSize.get(piece).getY());
            piece.setHeight(initialSize.get(piece).getZ());

            piece.setModelTransformations(initialTransformations.get(piece));
        }
        closedForRender = false;
    }

    public void restoreConfiguration() {
        setVisible(true);

        if (isLight)
            setLightPower(true);

        if (isDoorOrWindow)
            setDoorOrWindowState(true);
    }

    public void setVisible(boolean visible) {
        for (HomePieceOfFurniture piece : piecesOfFurniture)
            piece.setVisible(visible);
    }

    private String actionYaml(Action action, String value) {
        final Map<Action, String> actionToYamlString = new HashMap<Action, String>() {{
            put(Action.MORE_INFO, "more-info");
            put(Action.NAVIGATE, "navigate");
            put(Action.NONE, "none");
            put(Action.TOGGLE, "toggle");
        }};

        String yaml = actionToYamlString.get(action);

        if (action == Action.NAVIGATE)
            yaml += String.format("\n" +
                "      navigation_path: %s", value);

        return yaml;
    }

    public String buildYaml() {
        final Map<DisplayType, String> displayTypeToYamlString = new HashMap<DisplayType, String>() {{
            put(DisplayType.BADGE, "state-badge");
            put(DisplayType.ICON, "state-icon");
            put(DisplayType.LABEL, "state-label");
        }};

        if (displayCondition == Entity.DisplayCondition.NEVER || getAlwaysOn())
            return "";

        boolean deviceGroup = name.startsWith("device.");
        boolean combineIntoOneOval = displayType == DisplayType.LABEL
            && additionalEntities != null && !additionalEntities.trim().isEmpty();

        String conditionEntity = name;
        String yaml;
        if (deviceGroup) {
            List<String[]> lines = parseEntityTokens(selectedEntities);
            if (lines.isEmpty())
                /* No HA call while generating YAML, and the cached device list has no
                 * device -> entity mapping, so there is nothing to fall back to: leave a
                 * visible hint instead of dropping the marker silently. */
                return String.format("  # %s: no entities selected (plugin: entity options -> Entities / \"Load from HA\"), not shown\n",
                    name.replaceAll("[\\r\\n]", " "));
            conditionEntity = lines.get(0)[0];
            yaml = buildOvalYaml(lines);
        } else if (combineIntoOneOval) {
            /* The Attribute field may itself be an "entity_id|attribute" token (e.g. pointing
             * at a template helper) to source the primary line's value from a different entity
             * than this marker's own, while tap/hold actions and the display condition above
             * still apply to this marker's own entity (conditionEntity stays == name). */
            List<String[]> lines = new ArrayList<>();
            lines.add(primaryAttributeLine());
            lines.addAll(parseEntityTokens(additionalEntities));
            yaml = buildOvalYaml(lines);
        } else {
            String additionalYaml = "";
            if (displayType == DisplayType.ICON && ! iconOverride.isEmpty())
                additionalYaml = String.format("    icon: %s\n", iconOverride);
            /* A leading "|" ("|current_temperature") means "this marker's own entity"; emitting
             * it verbatim would turn the value into a YAML block scalar. */
            String[] primary = primaryAttributeLine();
            String ownAttribute = primary[0].equals(name) ? primary[1] : attribute;
            if (displayType == DisplayType.LABEL && !ownAttribute.isEmpty())
                additionalYaml = String.format("    attribute: %s\n", ownAttribute);
            if (name.startsWith("person.")) {
                StringBuilder initials = new StringBuilder();
                for (String word : title.split("\\s+"))
                    if (!word.isEmpty()) initials.append(Character.toUpperCase(word.charAt(0)));
                additionalYaml += String.format("    prefix: \"👤 %s: \"\n", initials.toString());
            }

            String elementType = displayTypeToYamlString.get(displayType);
            yaml = buildElementYaml(elementType, name, title, additionalYaml, position.y, position.x);
        }

        if (displayCondition == DisplayCondition.ALWAYS)
            return yaml;

        String state_condition = "state_not: unavailable";
        if (displayCondition != DisplayCondition.AVAILABLE)
            state_condition = "state: \"" + (displayCondition == DisplayCondition.WHEN_ON ? "on" : "off") + "\"";

        return String.format(
            "  - type: conditional\n" +
            "    conditions:\n" +
            "      - condition: state\n" +
            "        entity: %s\n" +
            "        %s\n" +
            "    elements:\n" +
            "%s",
            conditionEntity, state_condition, yaml.replaceAll(".*\\R", "    $0")
        );
    }

    /* The Attribute field as an [entityId, attribute] line: "attr" and "|attr" both refer to
     * this marker's own entity, "entity_id|attr" to another one. Never throws: a token without
     * an entity id (leading "|") is dropped by parseEntityTokens, so fall back to our own name. */
    private String[] primaryAttributeLine() {
        if (attribute == null || attribute.isEmpty())
            return new String[] {name, ""};
        if (!attribute.contains("|"))
            return new String[] {name, attribute};
        List<String[]> tokens = parseEntityTokens(attribute);
        if (!tokens.isEmpty())
            return tokens.get(0);
        return new String[] {name, attribute.substring(attribute.indexOf('|') + 1).trim()};
    }

    /* Parses a comma-separated list of "entity_id" or "entity_id|attribute" tokens. */
    private List<String[]> parseEntityTokens(String csv) {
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

    private String buildElementYaml(String elementType, String entityId, String elementTitle, String extraYaml, double top, double left) {
        /* "Active color" lets a marker override the icon color HA picks when the entity is
         * active/on, via CSS custom properties that HA's own icon color computation reads.
         * Only meaningful for state-icon - never set it for lights, since it would override
         * their real RGB color. Both a device_class-specific and the domain-generic variable
         * are emitted (when a device class is given) so it applies regardless of whether HA's
         * color lookup for this entity resolves through the specific or the generic path. */
        String activeColorStyleYaml = "";
        if (elementType.equals("state-icon") && !activeColor.isEmpty()) {
            String domain = name.contains(".") ? name.substring(0, name.indexOf('.')) : name;
            if (!activeColorDeviceClass.isEmpty())
                activeColorStyleYaml += String.format(
                    "      --state-%s-%s-on-color: \"%s\"\n", domain, activeColorDeviceClass, activeColor);
            activeColorStyleYaml += String.format(
                "      --state-%s-active-color: \"%s\"\n", domain, activeColor);
        }

        return String.format(Locale.US,
            "  - type: %s\n" +
            "    entity: %s\n" +
            "    title: %s\n" +
            "%s" +
            "    style:\n" +
            "      top: %.2f%%\n" +
            "      left: %.2f%%\n" +
            "      border-radius: 50%%\n" +
            "      text-align: center\n" +
            "      background-color: %s\n" +
            "      opacity: %d%%\n" +
            "      transform: translate(-50%%, -50%%) scale(%d%%)\n" +
            "%s" +
            "    tap_action:\n" +
            "      action: %s\n" +
            "    double_tap_action:\n" +
            "      action: %s\n" +
            "    hold_action:\n" +
            "      action: %s\n",
            elementType, entityId, elementTitle, extraYaml, top, left, backgroundColor, opacity, scale,
            activeColorStyleYaml,
            actionYaml(tapAction, tapActionValue), actionYaml(doubleTapAction, doubleTapActionValue), actionYaml(holdAction, holdActionValue));
    }

    /* Renders one or more entities as a single visual oval: the first state-label carries the
     * background pill (with extra bottom padding to cover the stacked lines), the rest sit
     * transparently below it, one value per line. lines entries are [entityId, attribute]. */
    private String buildOvalYaml(List<String[]> lines) {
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
                actionYaml(tapAction, tapActionValue), actionYaml(doubleTapAction, doubleTapActionValue), actionYaml(holdAction, holdActionValue)));
        }
        return result.toString();
    }

    private void saveInitialLightPowerValues() {
        if (!isLight)
            return;

        for (HomePieceOfFurniture piece : piecesOfFurniture) {
            HomeLight light = (HomeLight)piece;
            initialPower.put(light, light.getPower());
        }
    }

    private void saveInitialDoorOrWindowState() {
        /* While closed for a render the live pieces are not the original: keep the saved state */
        if (!isDoorOrWindow || closedForRender)
            return;

        for (HomePieceOfFurniture piece : piecesOfFurniture) {
            initialLocation.put(piece, new Point3f(piece.getX(), piece.getY(), piece.getElevation()));
            initialSize.put(piece, new Point3f(piece.getWidth(), piece.getDepth(), piece.getHeight()));
            initialTransformations.put(piece, piece.getModelTransformations());
        }
    }

    public void addPropertyChangeListener(Property property, PropertyChangeListener listener) {
        propertyChangeSupport.addPropertyChangeListener(property.name(), listener);
    }

    public void removePropertyChangeListener(Property property, PropertyChangeListener listener) {
        propertyChangeSupport.removePropertyChangeListener(property.name(), listener);
    }

    public String toString() {
        return name;
    }

    private <T extends Enum<T>> T getSavedEnumValue(Class<T> type, String name, T defaultValue) {
        try {
            return Enum.valueOf(type, settings.get(name, defaultValue.name()));
        } catch (IllegalArgumentException e) {
            settings.set(name, null);
        }
        return defaultValue;
    }

    private void loadDefaultAttributes() {
        HomePieceOfFurniture firstPiece = piecesOfFurniture.get(0);
        id = firstPiece.getId();
        name = firstPiece.getName();
        position = loadPosition();
        displayType = getSavedEnumValue(DisplayType.class, name + "." + SETTING_NAME_DISPLAY_TYPE, defaultDisplayType());
        iconOverride = settings.get(name + "." + SETTING_NAME_ICON_OVERRIDE, "");
        attribute = settings.get(name + "." + SETTING_NAME_ATTRIBUTE, defaultAttribute());
        additionalEntities = settings.get(name + "." + SETTING_NAME_ADDITIONAL_ENTITIES, defaultAdditionalEntities());
        selectedEntities = settings.get(name + "." + SETTING_NAME_SELECTED_ENTITIES, "");
        displayCondition = getSavedEnumValue(DisplayCondition.class, name + "." + SETTING_NAME_DISPLAY_CONDITION, DisplayCondition.ALWAYS);
        tapAction = getSavedEnumValue(Action.class, name + "." + SETTING_NAME_TAP_ACTION, defaultAction());
        tapActionValue = settings.get(name + "." + SETTING_NAME_TAP_ACTION_VALUE, "");
        doubleTapAction = getSavedEnumValue(Action.class, name + "." + SETTING_NAME_DOUBLE_TAP_ACTION, Action.NONE);
        doubleTapActionValue = settings.get(name + "." + SETTING_NAME_DOUBLE_TAP_ACTION_VALUE, "");
        holdAction = getSavedEnumValue(Action.class, name + "." + SETTING_NAME_HOLD_ACTION, Action.MORE_INFO);
        holdActionValue = settings.get(name + "." + SETTING_NAME_HOLD_ACTION_VALUE, "");
        String description = firstPiece.getDescription();
        if (description != null && !description.isEmpty()) {
            title = description;
        } else if (name != null && name.contains(".")) {
            String localPart = name.substring(name.indexOf('.') + 1);
            StringBuilder sb = new StringBuilder();
            for (String part : localPart.split("_")) {
                if (sb.length() > 0) sb.append(' ');
                if (!part.isEmpty()) sb.append(Character.toUpperCase(part.charAt(0))).append(part.substring(1));
            }
            title = sb.toString();
        } else {
            title = name;
        }
        opacity = settings.getInteger(name + "." + SETTING_NAME_OPACITY, 100);
        scale = settings.getInteger(name + "." + SETTING_NAME_SCALE, 100);
        backgroundColor = settings.get(name + "." + SETTING_NAME_BACKGROUND_COLOR, "rgba(255, 255, 255, 0.3)");
        activeColor = settings.get(name + "." + SETTING_NAME_ACTIVE_COLOR, "");
        activeColorDeviceClass = settings.get(name + "." + SETTING_NAME_ACTIVE_COLOR_DEVICE_CLASS, "");
        alwaysOn = settings.getBoolean(name + "." + SETTING_NAME_ALWAYS_ON, false);
        isRgb = settings.getBoolean(name + "." + SETTING_NAME_IS_RGB, false);
        displayFurnitureCondition = getSavedEnumValue(DisplayFurnitureCondition.class, name + "." + SETTING_NAME_DISPLAY_FURNITURE_CONDITION, DisplayFurnitureCondition.ALWAYS);
        displayFurnitureConditionValue = settings.get(name + "." + SETTING_NAME_DISPLAY_FURNITURE_CONDITION_VALUE, "");
        openFurnitureCondition = getSavedEnumValue(OpenFurnitureCondition.class, name + "." + SETTING_NAME_OPEN_FURNITURE_CONDITION, OpenFurnitureCondition.ALWAYS);
        openFurnitureConditionValue = settings.get(name + "." + SETTING_NAME_OPEN_FURNITURE_CONDITION_VALUE, "");

        isLight = firstPiece instanceof HomeLight;
        isDoorOrWindow = firstPiece instanceof HomeDoorOrWindow;
        saveInitialLightPowerValues();
        saveInitialDoorOrWindowState();
    }

    private DisplayType defaultDisplayType() {
        return (name.startsWith("sensor.") || name.startsWith("person.") || name.startsWith("device.")
            || name.startsWith("climate.") || name.startsWith("calendar.") || name.startsWith("todo.")) ? DisplayType.LABEL : DisplayType.ICON;
    }

    /* Calendar entities have no useful raw state for the floor plan (just on/off, meaning
     * "an event is happening right now") - the "message" attribute (the current/next event's
     * title) is the actually useful thing to show. Clicking still opens HA's native more-info
     * dialog, which renders a full month calendar for the entity - that's the only place a
     * real calendar view is possible, since picture-elements can't embed one directly. */
    private String defaultAttribute() {
        if (name.startsWith("calendar."))
            return "message";
        return "";
    }

    /* Climate entities default to a single pill showing the HVAC mode (state) plus the
     * current and target temperatures, mirroring the temperature + humidity oval for sensors. */
    private String defaultAdditionalEntities() {
        if (name.startsWith("climate."))
            return name + "|current_temperature," + name + "|temperature";
        return "";
    }

    public int compareTo(Entity other) {
        return getName().compareTo(other.getName());
    }

    private Action defaultAction() {
        String[] actionableEntityPrefixes = {
            "alarm_control_panel.",
            "button.",
            "cover.",
            "fan.",
            "humidifier.",
            "lawn_mower.",
            "light.",
            "lock.",
            "media_player.",
            "switch.",
            "vacuum.",
            "valve.",
            "water_header.",
        };

        for (String prefix : actionableEntityPrefixes ) {
            if (name.startsWith(prefix))
                return Action.TOGGLE;
        }
        return Action.MORE_INFO;
    }

    private Point2d loadPosition() {
        double leftPosition = settings.getDouble(name + "." + SETTING_NAME_LEFT_POSITION, -1);
        double topPosition = settings.getDouble(name + "." + SETTING_NAME_TOP_POSITION, -1);
        if (leftPosition != -1 || topPosition != -1) {
            isUserDefinedPosition = true;
            return new Point2d(leftPosition, topPosition);
        }

        isUserDefinedPosition = false;
        return new Point2d(0, 0);
    }

    private void closeDoorOrWindow(HomePieceOfFurniture piece) {
        /* Nothing to undo, or no model to load */
        if (piece.getModelTransformations() == null || piece.getModelTransformations().length == 0
                || piece.getModel() == null) {
            return;
        }

        /* Build 3D scene with floor plan piece */
        ModelManager modelManager = ModelManager.getInstance();
        BranchGroup sceneTree = new BranchGroup();
        TransformGroup modelTransformGroup = new TransformGroup();
        BranchGroup modelRoot;

        sceneTree.addChild(modelTransformGroup);
        try {
            modelRoot = modelManager.loadModel(piece.getModel());
        } catch (Exception ex) {
            return;
        }

        if (modelRoot.numChildren() == 0)
            return;

        Vector3f size = piece.getWidth() < 0 ? modelManager.getSize(modelRoot) : new Vector3f(piece.getWidth(), piece.getHeight(), piece.getDepth());
        HomePieceOfFurniture modelPiece = new HomePieceOfFurniture(new CatalogPieceOfFurniture(null, null, piece.getModel(), size.x, size.z, size.y, 0, false, null, null, piece.getModelRotation(), piece.getModelFlags(), null, null, 0, 0, 1, false));
        modelPiece.setX(0);
        modelPiece.setY(0);
        modelPiece.setElevation(-modelPiece.getHeight() / 2);

        HomePieceOfFurniture3D piece3D = new HomePieceOfFurniture3D(modelPiece, null);
        modelTransformGroup.addChild(piece3D);

        modelPiece.setModelTransformations(piece.getModelTransformations());
        piece3D.update();

        /* Remove transformations from 3D model and update modelPiece's size and location */
        BoundingBox oldBounds = modelManager.getBounds(piece3D);
        Point3d oldLower = new Point3d();
        oldBounds.getLower(oldLower);
        Point3d oldUpper = new Point3d();
        oldBounds.getUpper(oldUpper);

        setNodeTransformations(piece3D, null);

        BoundingBox newBounds = modelManager.getBounds(piece3D);
        Point3d newLower = new Point3d();
        newBounds.getLower(newLower);
        Point3d newUpper = new Point3d();
        newBounds.getUpper(newUpper);
        modelPiece.setX(modelPiece.getX() + (float)(newUpper.x + newLower.x) / 2 - (float)(oldUpper.x + oldLower.x) / 2);
        modelPiece.setY(modelPiece.getY() + (float)(newUpper.z + newLower.z) / 2 - (float)(oldUpper.z + oldLower.z) / 2);
        modelPiece.setElevation(modelPiece.getElevation() + (float)(newLower.y - oldLower.y));
        modelPiece.setWidth((float)(newUpper.x - newLower.x));
        modelPiece.setDepth((float)(newUpper.z - newLower.z));
        modelPiece.setHeight((float)(newUpper.y - newLower.y));
        modelPiece.setModelTransformations(null);

        /* Update location and size of the floor plan piece */
        float modelX = piece.isModelMirrored() ? -modelPiece.getX() : modelPiece.getX();
        float modelY = modelPiece.getY();
        float pieceX = (float)(piece.getX() + modelX * Math.cos(piece.getAngle()) - modelY * Math.sin(piece.getAngle()));
        float pieceY = (float)(piece.getY() + modelX * Math.sin(piece.getAngle()) + modelY * Math.cos(piece.getAngle()));
        float pieceElevation = piece.getElevation() + modelPiece.getElevation() + piece.getHeight() / 2;
        piece.setModelTransformations(new Transformation [0]);
        piece.setX(pieceX);
        piece.setY(pieceY);
        piece.setElevation(pieceElevation);
        piece.setWidth(modelPiece.getWidth());
        piece.setDepth(modelPiece.getDepth());
        piece.setHeight(modelPiece.getHeight());
    }

    private void setNodeTransformations(Node node, Transformation [] transformations) {
        if (node instanceof Group) {
            if (node instanceof TransformGroup
                    && node.getUserData() instanceof String
                    && ((String)node.getUserData()).endsWith(ModelManager.DEFORMABLE_TRANSFORM_GROUP_SUFFIX)) {
                TransformGroup transformGroup = (TransformGroup)node;
                transformGroup.setTransform(new Transform3D());
                if (transformations != null) {
                    String transformationName = (String)node.getUserData();
                    transformationName = transformationName.substring(0, transformationName.length() - ModelManager.DEFORMABLE_TRANSFORM_GROUP_SUFFIX.length());
                    for (Transformation transformation : transformations) {
                        if (transformationName.equals(transformation.getName())) {
                            float [][] matrix = transformation.getMatrix();
                            Matrix4f transformMatrix = new Matrix4f();
                            transformMatrix.setRow(0, matrix[0]);
                            transformMatrix.setRow(1, matrix[1]);
                            transformMatrix.setRow(2, matrix[2]);
                            transformMatrix.setRow(3, new float [] {0, 0, 0, 1});
                            transformGroup.setTransform(new Transform3D(transformMatrix));
                        }
                    }
                }
            }
            Enumeration<?> enumeration = ((Group)node).getAllChildren();
            while (enumeration.hasMoreElements()) {
                setNodeTransformations((Node)enumeration.nextElement(), transformations);
            }
        }
    }

}
