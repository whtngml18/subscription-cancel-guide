package com.whtngml.subscription_cancel_guide.mask;

import com.whtngml.subscription_cancel_guide.domain.MaskStatus;

import java.util.List;

/**
 * 관리자 화면에 보여 줄 캡처 한 장의 가리기 상태. 좌표는 원본 픽셀 기준(화면에서는 퍼센트로 바꾼다).
 * broken은 저장된 네모 목록을 읽을 수 없을 때 true이고, 그때 그림은 전체가 회색이다.
 */
public record ScreenshotMaskView(int order, MaskStatus status, int width, int height, List<MaskBox> boxes,
                                 boolean broken) {

    public boolean done() {
        return status == MaskStatus.DONE && !broken;
    }

    public boolean pending() {
        return status == MaskStatus.PENDING;
    }

    public boolean failed() {
        return status == MaskStatus.FAILED || (status == MaskStatus.DONE && broken);
    }

    /** 그림 주소에 붙여 네모가 바뀌면 브라우저가 새 그림을 받게 한다 */
    public int version() {
        return boxes.hashCode();
    }

    public double percentX(int value) {
        return width == 0 ? 0 : value * 100.0 / width;
    }

    public double percentY(int value) {
        return height == 0 ? 0 : value * 100.0 / height;
    }
}
