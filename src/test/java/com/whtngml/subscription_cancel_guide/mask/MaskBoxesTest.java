package com.whtngml.subscription_cancel_guide.mask;

import com.whtngml.subscription_cancel_guide.domain.MaskKind;
import com.whtngml.subscription_cancel_guide.domain.MaskSource;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class MaskBoxesTest {

    private static MaskBox ocr(int x, int y, int width, int height) {
        return new MaskBox(x, y, width, height, MaskKind.EMAIL, MaskSource.OCR, false);
    }

    private static MaskBox ai(int x, int y, int width, int height) {
        return new MaskBox(x, y, width, height, MaskKind.NAME, MaskSource.AI, false);
    }

    @Test
    void padsAndClips() {
        List<MaskBox> boxes = MaskBoxes.combine(List.of(ocr(2, 2, 10, 10)), List.of(), 100, 100);
        assertThat(boxes).containsExactly(ocr(0, 0, 18, 18));
    }

    @Test
    void dropsTooSmall() {
        // 넓힌 뒤 x 93~100(너비 7)로 잘려 8px보다 작다
        assertThat(MaskBoxes.combine(List.of(ocr(99, 50, 1, 1)), List.of(), 100, 100)).isEmpty();
    }

    @Test
    void mergesHalfOverlap() {
        List<MaskBox> boxes = MaskBoxes.combine(List.of(ocr(10, 10, 40, 20)), List.of(ai(12, 12, 40, 20)), 200, 200);
        assertThat(boxes).containsExactly(new MaskBox(4, 4, 54, 34, MaskKind.NAME, MaskSource.AI, false));
    }

    @Test
    void keepsSmallOverlapSeparate() {
        // 넓힌 뒤 (4,4,52,32)와 (44,4,52,32): 겹친 넓이 12×32 < 52×32의 절반
        List<MaskBox> boxes = MaskBoxes.combine(List.of(ocr(10, 10, 40, 20)), List.of(ai(50, 10, 40, 20)), 200, 200);
        assertThat(boxes).hasSize(2);
    }
}
