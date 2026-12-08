package com.whtngml.subscription_cancel_guide.ai;

import com.whtngml.subscription_cancel_guide.ai.AliasSuggestionClient.AliasSuggestions;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

// AI 별칭 후보 답 해석: 형식을 어긴 답은 버리고, 긴 값·개인정보·중복은 거른다
class AliasSuggestionClientTest {

    private final AliasSuggestionClient client =
            new AliasSuggestionClient(JsonMapper.builder().build(), "http://localhost", "", "test", false);

    @Test
    void readsJsonWrappedInCodeFence() {
        AliasSuggestions result = client.parse("""
                ```json
                {"englishNames":["Melon"],"companyNames":["카카오엔터테인먼트"],"appNames":[],"formerNames":["로엔"]}
                ```""");
        assertEquals(List.of("Melon"), result.englishNames());
        assertEquals(List.of("카카오엔터테인먼트"), result.companyNames());
        assertEquals(List.of("로엔"), result.formerNames());
    }

    @Test
    void brokenAnswerGivesNoSuggestions() {
        assertEquals(AliasSuggestions.empty(), client.parse("잘 모르겠어요"));
        assertEquals(AliasSuggestions.empty(), client.parse("{\"englishNames\": [\"Melon\""));
    }

    @Test
    void dropsLongPersonalAndDuplicateValues() {
        AliasSuggestions result = client.parse("{\"englishNames\":[\" Melon \",\"Melon\",\"" + "a".repeat(51)
                + "\",\"help@melon.com\",\"\"],\"companyNames\":null}");
        assertEquals(List.of("Melon"), result.englishNames());
        assertTrue(result.companyNames().isEmpty());
    }

    @Test
    void unavailableWithoutKey() {
        assertFalse(client.isAvailable());
        assertEquals(AliasSuggestions.empty(), client.suggest("멜론", null, List.of()));
    }
}
