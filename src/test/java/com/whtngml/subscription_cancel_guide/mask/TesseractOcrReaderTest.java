package com.whtngml.subscription_cancel_guide.mask;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class TesseractOcrReaderTest {

    @Test
    void parsesWordRowsOnly() {
        String tsv = String.join("\n",
                "level\tpage_num\tblock_num\tpar_num\tline_num\tword_num\tleft\ttop\twidth\theight\tconf\ttext",
                "1\t1\t0\t0\t0\t0\t0\t0\t720\t1280\t-1\t",
                "5\t1\t1\t1\t1\t1\t30\t40\t50\t20\t-1\t",
                "5\t1\t1\t1\t1\t2\t90\t40\t120\t22\t91.5\thong@test.com",
                "5\t1\t2\t1\t3\t1\t10\t300\t60\t25\t88\t결제");
        List<OcrWord> words = TesseractOcrReader.parseTsv(tsv);
        assertThat(words).containsExactly(
                new OcrWord("hong@test.com", 1, 1, 1, 90, 40, 120, 22),
                new OcrWord("결제", 2, 1, 3, 10, 300, 60, 25));
    }

    @Test
    void missingCommandIsUnavailable() {
        assertThat(new TesseractOcrReader("no-such-tesseract-xyz").isAvailable()).isFalse();
    }
}
