package com.aeglen.aio.config;

import com.aeglen.aio.data.AccountMode;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

class ProfileParityTest {

    private static final Path SAMPLE = Path.of("profiles/sample-profile.json");
    private static final Path SCHEMA = Path.of("profiles/profile.schema.json");

    private static String sample() throws IOException {
        return Files.readString(SAMPLE, StandardCharsets.UTF_8);
    }

    @Test
    void sampleLoadsUnderStrictBinding() throws IOException {
        ProfileConfig p = ProfileLoader.load(SAMPLE);
        assertEquals(4, p.tasks().size());
        assertInstanceOf(SkillingTaskConfig.class, p.tasks().get(0));
        assertInstanceOf(CombatTaskConfig.class, p.tasks().get(1));
        assertInstanceOf(QuestTaskConfig.class, p.tasks().get(3));
        assertTrue(p.account().mayBuyFromGe());
    }

    /** JSON → records → JSON is lossless: every JSON key has a record field and vice versa. */
    @Test
    void roundTripIsLossless() throws IOException {
        JsonNode original = ProfileLoader.mapper().readTree(sample());
        JsonNode roundTripped = ProfileLoader.toTree(ProfileLoader.fromJson(sample()));
        // Compare numbers by value: Jackson reads 5000 as IntNode but writes a long field as LongNode.
        Comparator<JsonNode> byValue = (a, b) -> a.isNumber() && b.isNumber()
                ? a.decimalValue().compareTo(b.decimalValue())
                : a.equals(b) ? 0 : 1;
        assertTrue(original.equals(byValue, roundTripped), "round trip changed the document:\n" + original + "\n" + roundTripped);
    }

    @Test
    void checkedInSchemaMatchesRecords() throws IOException {
        JsonNode onDisk = ProfileLoader.mapper().readTree(Files.readString(SCHEMA, StandardCharsets.UTF_8));
        assertEquals(ProfileSchemaGenerator.generate(), onDisk,
                "profiles/profile.schema.json is stale: run ProfileSchemaGenerator");
    }

    /** Every object in the sample has exactly the schema's required keys (parity in both directions). */
    @Test
    void sampleKeysMatchSchemaExactly() throws IOException {
        ObjectNode schema = ProfileSchemaGenerator.generate();
        JsonNode json = ProfileLoader.mapper().readTree(sample());
        assertConforms(json, resolve(schema, schema.get("$ref").asText()), schema, "$");
    }

    @Test
    void unknownKeyRejected() throws IOException {
        String bad = sample().replaceFirst("\"members\": true,", "\"members\": true, \"memebrs\": true,");
        assertThrows(ConfigValidationException.class, () -> ProfileLoader.fromJson(bad));
    }

    @Test
    void missingKeyRejected() throws IOException {
        String bad = sample().replaceFirst("\"autosaveOnStart\": true,", "");
        assertThrows(ConfigValidationException.class, () -> ProfileLoader.fromJson(bad));
    }

    @Test
    void stringForIntRejected() throws IOException {
        String bad = sample().replaceFirst("\"sellMinValueGp\": 5000", "\"sellMinValueGp\": \"5000\"");
        assertThrows(ConfigValidationException.class, () -> ProfileLoader.fromJson(bad));
    }

    @Test
    void ironmanWithGeRejected() throws IOException {
        String bad = sample().replaceFirst("\"mode\": \"STANDARD\"", "\"mode\": \"IRONMAN\"");
        ConfigValidationException e = assertThrows(ConfigValidationException.class, () -> ProfileLoader.fromJson(bad));
        assertTrue(e.getMessage().contains("GE"), e.getMessage());
    }

    @Test
    void ironmanWithGeDisabledAccepted() throws IOException {
        String ok = sample().replaceFirst("\"mode\": \"STANDARD\"", "\"mode\": \"IRONMAN\"")
                .replace("\"geBuyEnabled\": true", "\"geBuyEnabled\": false")
                .replace("\"geSellEnabled\": true", "\"geSellEnabled\": false");
        ProfileConfig p = ProfileLoader.fromJson(ok);
        assertEquals(AccountMode.IRONMAN, p.account().mode());
        assertFalse(p.account().mayBuyFromGe());
    }

    @Test
    void danglingLoadoutReferenceRejected() throws IOException {
        String bad = sample().replace("\"loadoutId\": \"questing\"", "\"loadoutId\": \"nope\"");
        assertThrows(ConfigValidationException.class, () -> ProfileLoader.fromJson(bad));
    }

    @Test
    void saveIsAtomicAndReloadable(@org.junit.jupiter.api.io.TempDir Path dir) throws IOException {
        ProfileConfig p = ProfileLoader.load(SAMPLE);
        Path out = dir.resolve("nested/profile.json");
        ProfileLoader.save(p, out);
        assertEquals(p, ProfileLoader.load(out));
        try (var files = Files.list(out.getParent())) {
            assertEquals(1, files.count(), "temp file left behind");
        }
    }

    // ------------------------------------------------------------ mini schema walker

    private static JsonNode resolve(JsonNode root, String ref) {
        return root.get("$defs").get(ref.substring("#/$defs/".length()));
    }

    private static void assertConforms(JsonNode value, JsonNode schema, JsonNode root, String path) {
        if (schema.has("$ref")) {
            assertConforms(value, resolve(root, schema.get("$ref").asText()), root, path);
            return;
        }
        if (schema.has("oneOf")) {
            String type = value.get("type").asText();
            for (JsonNode option : schema.get("oneOf")) {
                JsonNode target = resolve(root, option.get("$ref").asText());
                if (target.get("properties").get("type").get("const").asText().equals(type)) {
                    assertConforms(value, target, root, path);
                    return;
                }
            }
            fail(path + ": no oneOf branch for type " + type);
        }
        if (schema.has("enum")) {
            boolean found = false;
            for (JsonNode e : schema.get("enum")) {
                found |= e.asText().equals(value.asText());
            }
            assertTrue(found, path + ": " + value + " not in enum");
            return;
        }
        String type = schema.get("type").asText();
        switch (type) {
            case "object" -> {
                assertTrue(value.isObject(), path + " should be an object");
                if (schema.has("properties")) {
                    Set<String> required = new HashSet<>();
                    schema.get("required").forEach(r -> required.add(r.asText()));
                    Set<String> actual = new HashSet<>();
                    value.fieldNames().forEachRemaining(actual::add);
                    assertEquals(required, actual, path + " keys differ from record components");
                    for (Iterator<String> it = value.fieldNames(); it.hasNext(); ) {
                        String key = it.next();
                        JsonNode propSchema = schema.get("properties").get(key);
                        if (!propSchema.has("const")) {
                            assertConforms(value.get(key), propSchema, root, path + "." + key);
                        }
                    }
                } else {
                    value.fields().forEachRemaining(e -> assertConforms(e.getValue(), schema.get("additionalProperties"), root, path + "." + e.getKey()));
                }
            }
            case "array" -> {
                assertTrue(value.isArray(), path + " should be an array");
                for (int i = 0; i < value.size(); i++) {
                    assertConforms(value.get(i), schema.get("items"), root, path + "[" + i + "]");
                }
            }
            case "integer" -> assertTrue(value.isIntegralNumber(), path + " should be an integer");
            case "number" -> assertTrue(value.isNumber(), path + " should be a number");
            case "boolean" -> assertTrue(value.isBoolean(), path + " should be a boolean");
            case "string" -> assertTrue(value.isTextual(), path + " should be a string");
            default -> fail("unknown schema type " + type);
        }
    }
}
