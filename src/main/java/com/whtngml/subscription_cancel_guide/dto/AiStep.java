package com.whtngml.subscription_cancel_guide.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import tools.jackson.databind.annotation.JsonDeserialize;
import tools.jackson.databind.annotation.JsonSerialize;

import java.util.List;

// AI가 나눈 해지 단계 하나. position은 top-left, top-right, middle, bottom 중 하나.
// otherMenus는 그 화면에 보이는 다른 메뉴(글에 나온 이름만).
// image(맞는 캡처 번호)와 note(캡처와 다른 점)는 제보 검토용이라 단계로 옮기지 않는다. 캡처가 없으면 null.
// spec은 그림을 그릴 화면 명세(ScreenSpec). 틀리면 그 단계만 null로 읽는다. (screen은 화면 이름이라 이름이 다르다)
// capture는 실제 캡처로 보여 줄 때의 정보(StepCapture: 검토 중 계획 또는 공개 이미지 번호). 관리자만 정하고, 없으면 JSON에 쓰지 않는다.
public record AiStep(int order, String screen, String target, String position, List<String> otherMenus,
                     Integer image, String note,
                     @JsonSerialize(using = ScreenSpec.Raw.class) @JsonDeserialize(using = ScreenSpec.Lenient.class) ScreenSpec spec,
                     @JsonInclude(JsonInclude.Include.NON_NULL) @JsonDeserialize(using = StepCapture.Lenient.class) StepCapture capture) {

    public AiStep(int order, String screen, String target, String position, List<String> otherMenus,
                  Integer image, String note) {
        this(order, screen, target, position, otherMenus, image, note, null, null);
    }

    public AiStep(int order, String screen, String target, String position, List<String> otherMenus,
                  Integer image, String note, ScreenSpec spec) {
        this(order, screen, target, position, otherMenus, image, note, spec, null);
    }

    public AiStep withImage(Integer newImage) {
        return new AiStep(order, screen, target, position, otherMenus, newImage, note, spec, capture);
    }

    public AiStep withSpec(ScreenSpec newSpec) {
        return new AiStep(order, screen, target, position, otherMenus, image, note, newSpec, capture);
    }

    public AiStep withCapture(StepCapture newCapture) {
        return new AiStep(order, screen, target, position, otherMenus, image, note, spec, newCapture);
    }

    // 휴대폰 도식(fragments/phone)과 단계 저장에 쓰는 폼으로 바꾼다
    public GuideStepForm toForm() {
        GuideStepForm form = new GuideStepForm();
        form.setStepOrder(order);
        form.setScreenName(screen);
        form.setTargetLabel(target);
        form.setPosition(position);
        form.setOtherMenus(otherMenus == null || otherMenus.isEmpty() ? null : String.join("\n", otherMenus));
        form.setScreenSpecJson(spec == null ? null : spec.write());
        form.setCaptureId(capture == null ? null : capture.id());
        return form;
    }
}
