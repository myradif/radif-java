package me.radif;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;

class EnvironmentConformanceTest {

    private static final Map<String, Object> KIT = ConformanceKit.file("environments.json");

    @Test
    void theAddressesMatchTheKit() {
        assertEquals(KIT.get("production_base_url"), RadifClient.PRODUCTION_BASE_URL);
        assertEquals(KIT.get("sandbox_base_url"), RadifClient.SANDBOX_BASE_URL);
    }

    @TestFactory
    Stream<DynamicTest> everyCaseCallsItsAddressOrIsRefused() {
        List<Map<String, Object>> cases = ConformanceKit.cases(KIT);
        assertFalse(cases.isEmpty());
        return cases.stream().map(environmentCase -> DynamicTest.dynamicTest((String) environmentCase.get("name"),
                () -> assertCase(environmentCase)));
    }

    private static void assertCase(Map<String, Object> environmentCase) {
        String apiKey = (String) environmentCase.get("api_key");
        if (environmentCase.containsKey("error")) {
            RadifException refused = assertThrows(RadifException.class, () -> build(environmentCase));
            assertEquals(environmentCase.get("error"), refused.getCode());
            assertEquals(0, refused.getStatus());
            assertFalse(refused.getMessage().contains(apiKey));
            return;
        }
        assertEquals(environmentCase.get("base_url"), build(environmentCase).baseUrl());
    }

    private static RadifClient build(Map<String, Object> environmentCase) {
        RadifClient.Builder builder = RadifClient.builder((String) environmentCase.get("api_key"));
        if (environmentCase.containsKey("given_base_url")) {
            builder.baseUrl((String) environmentCase.get("given_base_url"));
        }
        if (environmentCase.containsKey("sandbox")) {
            builder.sandbox((Boolean) environmentCase.get("sandbox"));
        }
        return builder.build();
    }
}
