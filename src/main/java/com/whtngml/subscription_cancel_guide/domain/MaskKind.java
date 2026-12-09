package com.whtngml.subscription_cancel_guide.domain;

// 캡처에서 가린 개인정보의 종류. MANUAL은 관리자가 직접 그린 네모
public enum MaskKind {
    EMAIL("이메일"),
    PHONE("전화번호"),
    CARD("카드·계좌 번호"),
    NAME("이름"),
    ADDRESS("주소"),
    BIRTH("생년월일"),
    PHOTO("사진"),
    OTHER("개인정보"),
    MANUAL("직접");

    private final String label;

    MaskKind(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }

    /** AI가 보낸 종류 이름을 읽는다. 모르는 이름이나 MANUAL은 OTHER로 본다 */
    public static MaskKind fromAi(String name) {
        if (name == null) return OTHER;
        for (MaskKind kind : values()) {
            if (kind != MANUAL && kind.name().equals(name.strip())) return kind;
        }
        return OTHER;
    }
}
