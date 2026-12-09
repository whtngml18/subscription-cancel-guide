package com.whtngml.subscription_cancel_guide.mask;

import com.whtngml.subscription_cancel_guide.domain.MaskKind;
import com.whtngml.subscription_cancel_guide.domain.MaskSource;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class MaskBoxTest {

    private static MaskBox box(int x, int y, int width, int height) {
        return new MaskBox(x, y, width, height, MaskKind.EMAIL, MaskSource.OCR, false);
    }

    @Test
    void intersectionAndUnion() {
        MaskBox a = box(0, 0, 10, 10);
        MaskBox b = box(5, 5, 10, 10);
        assertThat(a.intersectionArea(b)).isEqualTo(25);
        MaskBox union = a.union(b, MaskKind.NAME, MaskSource.AI);
        assertThat(union).isEqualTo(new MaskBox(0, 0, 15, 15, MaskKind.NAME, MaskSource.AI, false));
        assertThat(a.intersectionArea(box(20, 20, 5, 5))).isZero();
    }

    @Test
    void fromAiFallsBackToOther() {
        assertThat(MaskKind.fromAi("NAME")).isEqualTo(MaskKind.NAME);
        assertThat(MaskKind.fromAi("nickname")).isEqualTo(MaskKind.OTHER);
        assertThat(MaskKind.fromAi("MANUAL")).isEqualTo(MaskKind.OTHER);
        assertThat(MaskKind.fromAi(null)).isEqualTo(MaskKind.OTHER);
    }
}
