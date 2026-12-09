package com.whtngml.subscription_cancel_guide.mask;

import java.util.List;

// 캡처에서 단어와 위치를 읽는다. 테스트에서는 가짜로 바꾼다
public interface OcrReader {
    boolean isAvailable();

    /** 읽지 못하면 OcrException */
    List<OcrWord> read(byte[] jpeg);
}
