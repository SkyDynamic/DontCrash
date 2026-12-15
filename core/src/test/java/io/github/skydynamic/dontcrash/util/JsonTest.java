package io.github.skydynamic.dontcrash.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

class JsonTest {
    @Test
    void roundTripsNestedStructures() {
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("id", "dontcrash");
        root.put("count", 3L);
        root.put("ratio", 0.5d);
        root.put("enabled", true);
        root.put("nothing", null);
        root.put("mods", List.of("a", "b"));
        root.put("中文", "测试 \"quoted\"\nnewline\ttab\\slash");

        String json = Json.write(root);
        Map<String, Object> parsed = Json.readObject(json);

        assertEquals("dontcrash", parsed.get("id"));
        assertEquals(3L, parsed.get("count"));
        assertEquals(0.5d, parsed.get("ratio"));
        assertEquals(Boolean.TRUE, parsed.get("enabled"));
        assertTrue(parsed.containsKey("nothing"));
        assertEquals(List.of("a", "b"), parsed.get("mods"));
        assertEquals("测试 \"quoted\"\nnewline\ttab\\slash", parsed.get("中文"));
    }

    @Test
    void parsesEmptyContainersAndUnicodeEscapes() {
        Map<String, Object> parsed = Json.readObject("{\"a\":[],\"b\":{},\"c\":\"\\u4e2d\"}");
        assertEquals(List.of(), parsed.get("a"));
        assertEquals(Map.of(), parsed.get("b"));
        assertEquals("中", parsed.get("c"));
    }

    @Test
    void writesValidJsonForArraysOfObjects() {
        String json = Json.write(List.of(Map.of("k", "v")));
        assertTrue(json.trim().startsWith("["));
        assertEquals("v", Json.readObject("{\"x\":" + json + "}").toString().contains("k") ? "v" : "no");
    }
}
