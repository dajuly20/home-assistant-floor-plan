package com.shmuelzon.HomeAssistantFloorPlan;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import com.eteks.sweethome3d.model.Home;

public class Settings {
    private static final String PROPERTY_PREFIX = "com.shmuelzon.HomeAssistantFloorPlan.";

    /* Keys already reported as unparsable (report once per key, not on every read) */
    private static final Set<String> reportedBrokenKeys = Collections.synchronizedSet(new HashSet<String>());

    private Home home;

    public Settings(Home home) {
        this.home = home;
    }

    public String get(String name, String defaultValue) {
        String value = home.getProperty(PROPERTY_PREFIX + name);
        if (value == null)
            return defaultValue;
        return value;
    }

    public String get(String name) {
        return get(name, null);
    }

    public boolean getBoolean(String name, boolean defaultValue) {
        return Boolean.valueOf(get(name, String.valueOf(defaultValue)));
    }

    public int getInteger(String name, int defaultValue) {
        String value = get(name);
        if (value == null)
            return defaultValue;
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException e) {
            reportBroken(name);
            return defaultValue;
        }
    }

    public long getLong(String name, long defaultValue) {
        String value = get(name);
        if (value == null)
            return defaultValue;
        try {
            return Long.parseLong(value.trim());
        } catch (NumberFormatException e) {
            reportBroken(name);
            return defaultValue;
        }
    }

    public List<Long> getListLong(String name, List<Long> defaultValue) {
        String values = get(name);

        if (values == null)
            return defaultValue;
        try {
            return Arrays.stream(values.split(",")).map(v -> Long.valueOf(v.trim())).collect(Collectors.toList());
        } catch (NumberFormatException e) {
            reportBroken(name);
            return defaultValue;
        }
    }

    public float getFloat(String name, float defaultValue) {
        String value = get(name);
        if (value == null)
            return defaultValue;
        try {
            float parsed = Float.parseFloat(value.trim());
            if (Float.isNaN(parsed) || Float.isInfinite(parsed))
                throw new NumberFormatException("not finite");
            return parsed;
        } catch (NumberFormatException e) {
            reportBroken(name);
            return defaultValue;
        }
    }

    public double getDouble(String name, double defaultValue) {
        String value = get(name);
        if (value == null)
            return defaultValue;
        try {
            double parsed = Double.parseDouble(value.trim());
            if (Double.isNaN(parsed) || Double.isInfinite(parsed))
                throw new NumberFormatException("not finite");
            return parsed;
        } catch (NumberFormatException e) {
            reportBroken(name);
            return defaultValue;
        }
    }

    /** Enum setting; unknown/broken names (e.g. from a newer or older plugin) give the default. */
    public <T extends Enum<T>> T getEnum(String name, Class<T> type, T defaultValue) {
        String value = get(name);
        if (value == null)
            return defaultValue;
        try {
            return Enum.valueOf(type, value.trim());
        } catch (IllegalArgumentException e) {
            reportBroken(name);
            return defaultValue;
        }
    }

    /* Only the key is logged, never the value (settings may hold the HA token) */
    private static void reportBroken(String name) {
        if (reportedBrokenKeys.add(name))
            System.err.println("HomeAssistantFloorPlan: ignoring unparsable setting '" + name + "', using default");
    }

    public void set(String name, String value) {
        /* XML 1.0 forbids most control chars; one NUL makes the whole .sh3d unreadable */
        if (value != null)
            value = value.replaceAll("[\\x00-\\x08\\x0B\\x0C\\x0E-\\x1F\\x7F\\uFFFE\\uFFFF]", "");
        String oldValue = get(name);

        if (oldValue != null && oldValue.equals(value))
            return;
        home.setProperty(PROPERTY_PREFIX + name, value);
        home.setModified(true);
    }

    public void setBoolean(String name, boolean value) {
        set(name, String.valueOf(value));
    }

    public void setInteger(String name, int value) {
        set(name, String.valueOf(value));
    }

    public void setLong(String name, long value) {
        set(name, String.valueOf(value));
    }

    public void setListLong(String name, List<Long> value) {
        set(name, String.join(",", value.stream().map(String::valueOf).collect(Collectors.toList())));
    }

    public void setDouble(String name, double value) {
        set(name, String.valueOf(value));
    }
};
