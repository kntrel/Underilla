package com.kntrel.mc.underilla.core.api;

import java.util.AbstractMap;
import java.util.HashMap;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * An immutable map of block-state properties.
 * Typed lookups return empty for missing keys and values that cannot be converted.
 */
public final class State extends AbstractMap<String, State.Property> {
    private static final State EMPTY = new State(Map.of());

    private final Map<String, Property> properties;

    /** Copies serialized block-state values into immutable property entries. */
    public State(Map<String, String> values) {
        Map<String, Property> properties = new HashMap<>();
        values.forEach((key, value) -> properties.put(key, new Property(value)));
        this.properties = Map.copyOf(properties);
    }

    public static State empty() {
        return EMPTY;
    }

    @Override
    public Property get(Object key) {
        return key == null ? null : properties.get(key);
    }

    @Override
    public boolean containsKey(Object key) {
        return key != null && properties.containsKey(key);
    }

    @Override
    public Set<Entry<String, Property>> entrySet() {
        return properties.entrySet();
    }

    public Optional<String> getString(String key) {
        return find(key).map(Property::getString);
    }

    public String getStringOrElse(String key, String fallback) {
        return getString(key).orElse(fallback);
    }

    public String getStringOrThrow(String key) {
        return require(key).getString();
    }

    public Optional<Integer> getInt(String key) {
        return find(key).flatMap(Property::getInt);
    }

    public boolean isInt(String key) {
        return getInt(key).isPresent();
    }

    public int getIntOrElse(String key, int fallback) {
        return getInt(key).orElse(fallback);
    }

    public int getIntOrThrow(String key) {
        return getInt(key).orElseThrow(() -> unresolved(key, "integer"));
    }

    public Optional<Boolean> getBoolean(String key) {
        return find(key).flatMap(Property::getBoolean);
    }

    public boolean isBoolean(String key) {
        return getBoolean(key).isPresent();
    }

    public boolean getBooleanOrElse(String key, boolean fallback) {
        return getBoolean(key).orElse(fallback);
    }

    public boolean getBooleanOrThrow(String key) {
        return getBoolean(key).orElseThrow(() -> unresolved(key, "boolean"));
    }

    public <E extends Enum<E>> Optional<E> getEnum(String key, Class<E> enumType) {
        return find(key).flatMap(property -> property.getEnum(enumType));
    }

    public <E extends Enum<E>> E getEnumOrElse(String key, Class<E> enumType, E fallback) {
        return getEnum(key, enumType).orElse(fallback);
    }

    public <E extends Enum<E>> E getEnumOrThrow(String key, Class<E> enumType) {
        return getEnum(key, enumType).orElseThrow(() -> unresolved(key, enumType.getSimpleName()));
    }

    private Optional<Property> find(String key) {
        return Optional.ofNullable(get(key));
    }

    private Property require(String key) {
        return find(key).orElseThrow(() -> new NoSuchElementException("Missing block-state property '" + key + "'"));
    }

    private NoSuchElementException unresolved(String key, String type) {
        Property property = require(key);
        return new NoSuchElementException(
                "Block-state property '" + key + "' has value '" + property.getString() + "', expected " + type);
    }

    /** One serialized block-state value, with typed accessors for Minecraft property values. */
    public record Property(String value) {

        public Property {
            Objects.requireNonNull(value, "value");
        }

        public String getString() {
            return value;
        }

        /** Returns empty if the value cannot be represented as an int. */
        public Optional<Integer> getInt() {
            try {
                return Optional.of(Integer.parseInt(value));
            } catch (NumberFormatException ignored) {
                return Optional.empty();
            }
        }

        public boolean isInt() {
            return getInt().isPresent();
        }

        public int getIntOrElse(int fallback) {
            return getInt().orElse(fallback);
        }

        public int getIntOrThrow() {
            return getInt().orElseThrow(() -> invalidValue("integer"));
        }

        /** Recognizes Minecraft's serialized boolean values, {@code true} and {@code false}. */
        public Optional<Boolean> getBoolean() {
            return switch (value) {
                case "true" -> Optional.of(true);
                case "false" -> Optional.of(false);
                default -> Optional.empty();
            };
        }

        public boolean isBoolean() {
            return getBoolean().isPresent();
        }

        public boolean getBooleanOrElse(boolean fallback) {
            return getBoolean().orElse(fallback);
        }

        public boolean getBooleanOrThrow() {
            return getBoolean().orElseThrow(() -> invalidValue("boolean"));
        }

        /** Matches a serialized name such as {@code north} against enum constant names, ignoring case. */
        public <E extends Enum<E>> Optional<E> getEnum(Class<E> enumType) {
            for (E constant : enumType.getEnumConstants()) {
                if (constant.name().equalsIgnoreCase(value)) {
                    return Optional.of(constant);
                }
            }
            return Optional.empty();
        }

        public <E extends Enum<E>> E getEnumOrElse(Class<E> enumType, E fallback) {
            return getEnum(enumType).orElse(fallback);
        }

        public <E extends Enum<E>> E getEnumOrThrow(Class<E> enumType) {
            return getEnum(enumType).orElseThrow(() -> invalidValue(enumType.getSimpleName()));
        }

        private NoSuchElementException invalidValue(String type) {
            return new NoSuchElementException("Block-state value '" + value + "' is not a valid " + type);
        }
    }
}
