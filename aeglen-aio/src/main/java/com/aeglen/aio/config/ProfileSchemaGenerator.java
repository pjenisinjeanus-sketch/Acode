package com.aeglen.aio.config;

import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.io.IOException;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.RecordComponent;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

/**
 * Derives a JSON Schema (draft 2020-12) directly from the config records by reflection, so
 * the schema can never drift from the Java types. Every property is required and
 * {@code additionalProperties} is false, mirroring {@link ProfileLoader}'s strictness. Run
 * {@code main} to regenerate {@code profiles/profile.schema.json}.
 */
public final class ProfileSchemaGenerator {

    private static final JsonNodeFactory F = JsonNodeFactory.instance;

    private final ObjectNode defs = F.objectNode();

    private ProfileSchemaGenerator() {
    }

    public static ObjectNode generate() {
        ProfileSchemaGenerator g = new ProfileSchemaGenerator();
        ObjectNode root = F.objectNode();
        root.put("$schema", "https://json-schema.org/draft/2020-12/schema");
        root.put("$id", "https://aeglen.local/schemas/profile-v" + ProfileConfig.CURRENT_SCHEMA_VERSION + ".json");
        root.put("title", "Aeglen AIO profile");
        root.put("$ref", g.refFor(ProfileConfig.class));
        root.set("$defs", g.defs);
        return root;
    }

    public static void main(String[] args) throws IOException {
        Path out = Path.of(args.length > 0 ? args[0] : "profiles/profile.schema.json");
        Files.writeString(out, ProfileLoader.mapper().writeValueAsString(generate()) + System.lineSeparator(), StandardCharsets.UTF_8);
    }

    private String refFor(Class<?> type) {
        String name = type.getSimpleName();
        if (!defs.has(name)) {
            defs.putObject(name); // placeholder breaks recursion
            defs.set(name, type.isInterface() && type.isSealed() ? sealedSchema(type) : recordSchema(type, null));
        }
        return "#/$defs/" + name;
    }

    private ObjectNode recordSchema(Class<?> type, String discriminatorValue) {
        if (!type.isRecord()) {
            throw new IllegalArgumentException("config types must be records: " + type.getName());
        }
        ObjectNode schema = F.objectNode();
        schema.put("type", "object");
        schema.put("additionalProperties", false);
        ObjectNode props = schema.putObject("properties");
        ArrayNode required = schema.putArray("required");
        if (discriminatorValue != null) {
            String prop = discriminatorProperty(type);
            props.putObject(prop).put("const", discriminatorValue);
            required.add(prop);
        }
        for (RecordComponent c : type.getRecordComponents()) {
            props.set(c.getName(), schemaFor(c.getGenericType()));
            required.add(c.getName());
        }
        return schema;
    }

    private ObjectNode sealedSchema(Class<?> type) {
        JsonSubTypes subTypes = type.getAnnotation(JsonSubTypes.class);
        if (subTypes == null) {
            throw new IllegalArgumentException("sealed config interface lacks @JsonSubTypes: " + type.getName());
        }
        ObjectNode schema = F.objectNode();
        ArrayNode oneOf = schema.putArray("oneOf");
        for (JsonSubTypes.Type sub : subTypes.value()) {
            String subName = sub.value().getSimpleName();
            if (!defs.has(subName)) {
                defs.putObject(subName);
                defs.set(subName, recordSchema(sub.value(), sub.name()));
            }
            oneOf.addObject().put("$ref", "#/$defs/" + subName);
        }
        return schema;
    }

    private static String discriminatorProperty(Class<?> recordType) {
        for (Class<?> iface : recordType.getInterfaces()) {
            JsonTypeInfo info = iface.getAnnotation(JsonTypeInfo.class);
            if (info != null) {
                return info.property();
            }
        }
        throw new IllegalArgumentException("no @JsonTypeInfo on interfaces of " + recordType.getName());
    }

    private ObjectNode schemaFor(Type type) {
        ObjectNode s = F.objectNode();
        if (type instanceof ParameterizedType p) {
            Class<?> raw = (Class<?>) p.getRawType();
            if (List.class.isAssignableFrom(raw)) {
                s.put("type", "array");
                s.set("items", schemaFor(p.getActualTypeArguments()[0]));
                return s;
            }
            if (Map.class.isAssignableFrom(raw)) {
                if (p.getActualTypeArguments()[0] != String.class) {
                    throw new IllegalArgumentException("only Map<String, V> is supported in config");
                }
                s.put("type", "object");
                s.set("additionalProperties", schemaFor(p.getActualTypeArguments()[1]));
                return s;
            }
            throw new IllegalArgumentException("unsupported generic config type " + type);
        }
        Class<?> c = (Class<?>) type;
        if (c == int.class || c == Integer.class) {
            s.put("type", "integer");
            s.put("minimum", Integer.MIN_VALUE);
            s.put("maximum", Integer.MAX_VALUE);
        } else if (c == long.class || c == Long.class) {
            s.put("type", "integer");
        } else if (c == double.class || c == Double.class) {
            s.put("type", "number");
        } else if (c == boolean.class || c == Boolean.class) {
            s.put("type", "boolean");
        } else if (c == String.class) {
            s.put("type", "string");
        } else if (c.isEnum()) {
            ArrayNode values = s.putArray("enum");
            for (Object constant : c.getEnumConstants()) {
                values.add(((Enum<?>) constant).name());
            }
        } else if (c.isRecord() || (c.isInterface() && c.isSealed())) {
            s.put("$ref", refFor(c));
        } else {
            throw new IllegalArgumentException("unsupported config type " + c.getName());
        }
        return s;
    }
}
