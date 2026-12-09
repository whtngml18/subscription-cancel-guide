package com.whtngml.subscription_cancel_guide.mask;

import com.whtngml.subscription_cancel_guide.domain.MaskKind;
import com.whtngml.subscription_cancel_guide.domain.MaskSource;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class OcrMaskFinderTest {

    private static OcrWord word(String text, int line, int left, int width) {
        return new OcrWord(text, 1, 1, line, left, 100, width, 20);
    }

    @Test
    void emailWordBox() {
        List<MaskBox> boxes = OcrMaskFinder.find(List.of(word("메일", 1, 10, 60), word("a@b.co", 1, 80, 90)));
        assertThat(boxes).containsExactly(new MaskBox(80, 100, 90, 20, MaskKind.EMAIL, MaskSource.OCR, false));
    }

    @Test
    void phoneAcrossWords() {
        // 왼쪽 순서가 뒤섞여 들어와도 줄 안에서 왼쪽부터 잇는다
        List<MaskBox> boxes = OcrMaskFinder.find(List.of(
                word("1234", 1, 60, 40), word("010", 1, 10, 30), word("5678", 1, 110, 40)));
        assertThat(boxes).containsExactly(new MaskBox(10, 100, 140, 20, MaskKind.PHONE, MaskSource.OCR, false));
    }

    @Test
    void separateLinesDoNotJoin() {
        assertThat(OcrMaskFinder.find(List.of(word("010", 1, 10, 30), word("1234", 2, 10, 40), word("5678", 2, 60, 40))))
                .isEmpty();
    }

    @Test
    void hasPersonalInfo() {
        assertThat(OcrMaskFinder.hasPersonalInfo(List.of(word("정기", 1, 0, 30), word("결제", 1, 40, 30), word("취소", 1, 80, 30))))
                .isFalse();
        assertThat(OcrMaskFinder.hasPersonalInfo(List.of(word("me@test.com", 1, 0, 90)))).isTrue();
    }
}
