package me.radif;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;

class MatchingConformanceTest {

    private static final Map<String, Object> KIT = ConformanceKit.file("matching.json");

    @TestFactory
    Stream<DynamicTest> everyCaseGivesItsVerdictAndFieldsInOrder() {
        Map<String, Object> expectedJson = ConformanceKit.object(KIT.get("expected"));
        ExpectedPayment expected = new ExpectedPayment((String) expectedJson.get("payment_id"),
                (String) expectedJson.get("order_id"), (Long) expectedJson.get("amount"),
                (String) expectedJson.get("currency"));
        List<Map<String, Object>> cases = ConformanceKit.cases(KIT);
        assertFalse(cases.isEmpty());
        return cases.stream().map(matchingCase -> DynamicTest.dynamicTest((String) matchingCase.get("name"),
                () -> assertCase(matchingCase, expected)));
    }

    private static void assertCase(Map<String, Object> matchingCase, ExpectedPayment expected) {
        String body = Json.write(matchingCase.get("payment"));
        if (Boolean.TRUE.equals(matchingCase.get("wrong_type"))) {
            assertThrows(JsonException.class, () -> Payment.fromJson(body));
            return;
        }
        PaymentMatch match = RadifClient.matchPayment(Payment.fromJson(body), expected);
        assertEquals(matchingCase.get("verdict"), match.getVerdict().value());
        assertEquals(matchingCase.get("mismatched"), match.getMismatchedFields());
    }
}
