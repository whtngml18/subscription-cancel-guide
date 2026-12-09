package com.whtngml.subscription_cancel_guide.mask;

// OCR이 읽은 단어 하나와 그 위치(픽셀). block·paragraph·line 번호가 같으면 같은 줄이다
public record OcrWord(String text, int block, int paragraph, int line, int left, int top, int width, int height) {
}
