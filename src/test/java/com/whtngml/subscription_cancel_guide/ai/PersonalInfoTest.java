package com.whtngml.subscription_cancel_guide.ai;

import com.whtngml.subscription_cancel_guide.domain.MaskKind;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

class PersonalInfoTest {

    @ParameterizedTest
    @ValueSource(strings = {"me@test.com", "010-1234-5678", "01012345678", "1234 5678 9012 3456"})
    void 개인정보로_본다(String text) {
        assertThat(PersonalInfo.contains(text)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"1:1 문의", "2026-11 결제 내역", "고객센터 1588-0000", "멤버십 해지"})
    void 메뉴_이름은_개인정보가_아니다(String text) {
        assertThat(PersonalInfo.contains(text)).isFalse();
    }

    @Test
    void findReturnsRangesAndKinds() {
        String text = "문의 a.b@test.com 010-1234-5678";
        var matches = PersonalInfo.find(text);
        assertThat(matches).hasSize(2);
        assertThat(matches.get(0).kind()).isEqualTo(MaskKind.EMAIL);
        assertThat(text.substring(matches.get(0).start(), matches.get(0).end())).isEqualTo("a.b@test.com");
        assertThat(matches.get(1).kind()).isEqualTo(MaskKind.PHONE);
        assertThat(text.substring(matches.get(1).start(), matches.get(1).end())).isEqualTo("010-1234-5678");
    }

    @Test
    void findCardNumber() {
        var matches = PersonalInfo.find("카드 1234 5678 9012 3456");
        assertThat(matches).hasSize(1);
        assertThat(matches.getFirst().kind()).isEqualTo(MaskKind.CARD);
    }

    @Test
    void findIgnoresMenus() {
        assertThat(PersonalInfo.find("고객센터 1588-0000")).isEmpty();
        assertThat(PersonalInfo.find("1:1 문의")).isEmpty();
        assertThat(PersonalInfo.find(null)).isEmpty();
    }
}
