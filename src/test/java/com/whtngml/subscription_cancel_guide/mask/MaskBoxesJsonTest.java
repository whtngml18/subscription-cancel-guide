package com.whtngml.subscription_cancel_guide.mask;

import com.whtngml.subscription_cancel_guide.domain.MaskKind;
import com.whtngml.subscription_cancel_guide.domain.MaskSource;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MaskBoxesJsonTest {

    private final MaskBoxesJson json = new MaskBoxesJson(JsonMapper.builder().build());

    @Test
    void roundTrip() {
        List<MaskBox> boxes = List.of(
                new MaskBox(1, 2, 30, 40, MaskKind.PHONE, MaskSource.OCR, false),
                new MaskBox(5, 6, 70, 80, MaskKind.MANUAL, MaskSource.ADMIN, true));
        assertThat(json.read(json.write(boxes))).isEqualTo(boxes);
        assertThat(json.read(null)).isEmpty();
        assertThat(json.read("")).isEmpty();
        assertThatThrownBy(() -> json.read("{oops")).isInstanceOf(IllegalStateException.class);
    }
}
