package tcraft.api;

/// Plugin-private key-value storage persisted in
/// `.tcl/plugins/.data/<id>/storage.properties`.
///
/// Values are stored as strings; use the typed getters for numbers and booleans.
public final class Storage {

    private final PluginHost host;

    Storage(PluginHost host) {
        this.host = host;
    }

    /// Returns the stored string, or `defaultValue` when the key is absent.
    public String get(String key, String defaultValue) {
        return host.storageGet(key, defaultValue);
    }

    /// Returns the stored string, or an empty string when the key is absent.
    public String get(String key) {
        return host.storageGet(key, "");
    }

    /// Parses the stored value; returns `defaultValue` when absent or malformed.
    public int getInt(String key, int defaultValue) {
        try {
            return Integer.parseInt(host.storageGet(key, String.valueOf(defaultValue)));
        } catch (Exception e) {
            return defaultValue;
        }
    }

    /// Parses the stored value; returns `defaultValue` when absent or malformed.
    public long getLong(String key, long defaultValue) {
        try {
            return Long.parseLong(host.storageGet(key, String.valueOf(defaultValue)));
        } catch (Exception e) {
            return defaultValue;
        }
    }

    /// Parses the stored value; returns `defaultValue` when absent or malformed.
    public double getDouble(String key, double defaultValue) {
        try {
            return Double.parseDouble(host.storageGet(key, String.valueOf(defaultValue)));
        } catch (Exception e) {
            return defaultValue;
        }
    }

    /// Returns true only when the stored text equals `true`, ignoring case.
    ///
    /// A missing key supplies `defaultValue`; other unparsable text becomes false.
    public boolean getBool(String key, boolean defaultValue) {
        return Boolean.parseBoolean(host.storageGet(key, String.valueOf(defaultValue)));
    }

    /// Stores the string form of `value`; `null` becomes an empty string.
    ///
    /// The change stays in memory until `save` is called.
    public void set(String key, Object value) {
        host.storageSet(key, value == null ? "" : String.valueOf(value));
    }

    /// Persists the current values to disk.
    public void save() {
        host.storageSave();
    }
}
