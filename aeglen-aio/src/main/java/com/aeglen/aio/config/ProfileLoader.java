package com.aeglen.aio.config;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.cfg.CoercionAction;
import com.fasterxml.jackson.databind.cfg.CoercionInputShape;
import com.fasterxml.jackson.databind.exc.ValueInstantiationException;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.databind.type.LogicalType;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/**
 * Strict JSON binding for profiles. Unknown keys, missing keys, explicit nulls, duplicate
 * keys, trailing content and type coercions (e.g. {@code "5"} for an int) are all errors:
 * this strictness is what makes the JSON ⇄ record mapping provably 1:1.
 */
public final class ProfileLoader {

    private static final ObjectMapper MAPPER = JsonMapper.builder()
            .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .enable(DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES)
            .enable(DeserializationFeature.FAIL_ON_MISSING_CREATOR_PROPERTIES)
            .enable(DeserializationFeature.FAIL_ON_NULL_CREATOR_PROPERTIES)
            .enable(DeserializationFeature.FAIL_ON_NUMBERS_FOR_ENUMS)
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .enable(DeserializationFeature.FAIL_ON_READING_DUP_TREE_KEY)
            .disable(DeserializationFeature.ACCEPT_FLOAT_AS_INT)
            .enable(JsonParser.Feature.STRICT_DUPLICATE_DETECTION)
            .enable(SerializationFeature.INDENT_OUTPUT)
            .enable(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS)
            .build();

    static {
        // Reject cross-type coercions so e.g. "5" never silently binds to an int field.
        MAPPER.coercionConfigFor(LogicalType.Integer)
                .setCoercion(CoercionInputShape.String, CoercionAction.Fail)
                .setCoercion(CoercionInputShape.Float, CoercionAction.Fail);
        MAPPER.coercionConfigFor(LogicalType.Float)
                .setCoercion(CoercionInputShape.String, CoercionAction.Fail);
        MAPPER.coercionConfigFor(LogicalType.Boolean)
                .setCoercion(CoercionInputShape.String, CoercionAction.Fail)
                .setCoercion(CoercionInputShape.Integer, CoercionAction.Fail);
        MAPPER.coercionConfigFor(LogicalType.Textual)
                .setCoercion(CoercionInputShape.Integer, CoercionAction.Fail)
                .setCoercion(CoercionInputShape.Float, CoercionAction.Fail)
                .setCoercion(CoercionInputShape.Boolean, CoercionAction.Fail);
    }

    private ProfileLoader() {
    }

    /** The shared strict mapper (also used by tests and the schema generator). */
    public static ObjectMapper mapper() {
        return MAPPER;
    }

    public static ProfileConfig load(Path path) throws IOException {
        return fromJson(Files.readString(path, StandardCharsets.UTF_8));
    }

    /**
     * Parses and validates a profile.
     *
     * @throws ConfigValidationException for any structural or semantic problem, with the
     *                                   JSON path of the offending field when available
     */
    public static ProfileConfig fromJson(String json) {
        try {
            return MAPPER.readValue(json, ProfileConfig.class);
        } catch (ValueInstantiationException e) {
            Throwable cause = e.getCause() instanceof ConfigValidationException ? e.getCause() : e;
            throw new ConfigValidationException("invalid profile at " + e.getPathReference() + ": " + cause.getMessage(), cause);
        } catch (JsonProcessingException e) {
            throw new ConfigValidationException("invalid profile JSON: " + e.getOriginalMessage() + " at " + e.getLocation(), e);
        }
    }

    public static String toJson(ProfileConfig profile) {
        try {
            return MAPPER.writeValueAsString(profile) + System.lineSeparator();
        } catch (JsonProcessingException e) {
            throw new ConfigValidationException("profile could not be serialised: " + e.getOriginalMessage(), e);
        }
    }

    public static JsonNode toTree(ProfileConfig profile) {
        return MAPPER.valueToTree(profile);
    }

    /**
     * Writes atomically (temp file + move) so a crash mid-save never leaves a truncated
     * profile that would then fail to load on the next start.
     */
    public static void save(ProfileConfig profile, Path path) throws IOException {
        Path absolute = path.toAbsolutePath();
        Path dir = absolute.getParent();
        if (dir != null) {
            Files.createDirectories(dir);
        }
        Path tmp = Files.createTempFile(dir, absolute.getFileName().toString(), ".tmp");
        try {
            Files.writeString(tmp, toJson(profile), StandardCharsets.UTF_8);
            try {
                Files.move(tmp, absolute, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(tmp, absolute, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(tmp);
        }
    }
}
