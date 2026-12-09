package com.whtngml.subscription_cancel_guide.mask;

import com.whtngml.subscription_cancel_guide.domain.MaskKind;
import com.whtngml.subscription_cancel_guide.domain.MaskSource;

/**
 * 캡처에서 가릴 네모 하나. 좌표는 저장된 JPEG 픽셀 기준.
 * checked는 "개인정보 아님 확인"을 이미 요청했다가 개인정보로 보여 거절된 네모.
 */
public record MaskBox(int x, int y, int width, int height, MaskKind kind, MaskSource source, boolean checked) {

    public int right() {
        return x + width;
    }

    public int bottom() {
        return y + height;
    }

    public long area() {
        return (long) width * height;
    }

    public long intersectionArea(MaskBox other) {
        long w = Math.min(right(), other.right()) - Math.max(x, other.x);
        long h = Math.min(bottom(), other.bottom()) - Math.max(y, other.y);
        return w > 0 && h > 0 ? w * h : 0;
    }

    public MaskBox withChecked() {
        return new MaskBox(x, y, width, height, kind, source, true);
    }

    /** 두 네모를 감싸는 네모 */
    public MaskBox union(MaskBox other, MaskKind kind, MaskSource source) {
        int left = Math.min(x, other.x);
        int top = Math.min(y, other.y);
        return new MaskBox(left, top, Math.max(right(), other.right()) - left,
                Math.max(bottom(), other.bottom()) - top, kind, source, false);
    }
}
