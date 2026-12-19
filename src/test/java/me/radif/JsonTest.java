package me.radif;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class JsonTest {

    @Test
    void readsStringsWithEveryEscape() {
        assertEquals("a\"b\\c/d\b\f\n\r\t", Json.parse("\"a\\\"b\\\\c\\/d\\b\\f\\n\\r\\t\""));
    }

    @Test
    void readsUnicodeEscapesIncludingSurrogatePairs() {
        assertEquals("سفارش ۷۷", Json.parse("\"\\u0633\\u0641\\u0627\\u0631\\u0634 \\u06f7\\u06f7\""));
        assertEquals("\uD83D\uDE00", Json.parse("\"\\ud83d\\ude00\""));
    }

    @Test
    void readsRawUtf8Text() {
        assertEquals("سفارش", Json.parse("\"سفارش\""));
    }

    @Test
    void readsIntegersAsLong() {
        assertEquals(1250000L, Json.parse("1250000"));
        assertEquals(-7L, Json.parse("-7"));
        assertEquals(0L, Json.parse("0"));
        assertEquals(Long.MAX_VALUE, Json.parse("9223372036854775807"));
    }

    @Test
    void keepsNumbersThatAreNotLongsAsBigDecimal() {
        assertEquals(new BigDecimal("1250000.5"), Json.parse("1250000.5"));
        assertEquals(new BigDecimal("1e3"), Json.parse("1e3"));
        assertEquals(new BigDecimal("9223372036854775808"), Json.parse("9223372036854775808"));
    }

    @Test
    void readsLiteralsAndNesting() {
        Map<String, Object> object = Json.parseObject(" {\"a\": [true, false, null, {\"b\": []}], \"c\": {}} ");
        List<?> array = (List<?>) object.get("a");
        assertEquals(Boolean.TRUE, array.get(0));
        assertEquals(Boolean.FALSE, array.get(1));
        assertNull(array.get(2));
        assertTrue(object.containsKey("c"));
        assertEquals(Arrays.asList("a", "c"), Arrays.asList(object.keySet().toArray()));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "", "{", "[1,]", "{\"a\":1,}", "{\"a\" 1}", "\"unterminated", "\"bad \\x escape\"",
        "\"\\u12\"", "01", "1.", "-", "1e", "tru", "nul", "{} {}", "{\"a\":1,\"a\":2}", "[1 2]",
        "\"tab\there\"", "{1:2}", "\"\\u\uff10\uff10\uff14\uff11\"", "1e99999999999", "[1.5e-99999999999]"
    })
    void refusesInvalidJson(String text) {
        assertThrows(JsonException.class, () -> Json.parse(text));
    }

    @Test
    void refusesDeepNesting() {
        String deep = "[".repeat(100) + "]".repeat(100);
        assertThrows(JsonException.class, () -> Json.parse(deep));
    }

    @Test
    void writesObjectsThatReadBack() {
        Map<String, Object> object = new LinkedHashMap<>();
        object.put("text", "quote \" backslash \\ newline \n control \u0001 persian سفارش");
        object.put("amount", 1250000L);
        object.put("none", null);
        object.put("flag", true);
        object.put("list", Arrays.asList(1L, "two"));
        String written = Json.write(object);
        assertEquals(object, Json.parse(written));
        assertTrue(written.contains("\\u0001"));
    }

    @Test
    void refusesToWriteFloatingPointNumbers() {
        assertThrows(JsonException.class, () -> Json.write(1.5));
    }

    @Test
    void fieldsRefuseWrongTypesAndMissingMembers() {
        JsonFields fields = JsonFields.parse("{\"s\":1,\"n\":\"1\",\"f\":1.5,\"z\":null,\"t\":\"yesterday\"}");
        assertThrows(JsonException.class, () -> fields.requireString("s"));
        assertThrows(JsonException.class, () -> fields.requireLong("n"));
        assertThrows(JsonException.class, () -> fields.requireLong("f"));
        assertThrows(JsonException.class, () -> fields.requireString("z"));
        assertThrows(JsonException.class, () -> fields.requireString("absent"));
        assertThrows(JsonException.class, () -> fields.requireInstant("t"));
        assertNull(fields.optionalString("z"));
        assertNull(fields.optionalString("absent"));
    }

    @Test
    void fieldsReadTimesWithOffsetsAndFractionsAsUtc() {
        JsonFields fields = JsonFields.parse("{\"a\":\"2026-12-15T13:30:00.250+03:30\",\"b\":\"2026-12-15T10:00:00Z\"}");
        assertEquals("2026-12-15T10:00:00.250Z", fields.requireInstant("a").toString());
        assertEquals("2026-12-15T10:00:00Z", fields.requireInstant("b").toString());
    }
}
