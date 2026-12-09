package com.whtngml.subscription_cancel_guide.dto;

import com.whtngml.subscription_cancel_guide.domain.GuideStep;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

import java.util.List;

@Getter
@Setter
public class GuideStepForm {

    @NotNull(message = "단계 번호를 입력해 주세요.")
    @Min(value = 1, message = "단계 번호는 1부터 시작해요.")
    @Max(value = 50, message = "단계 번호는 50까지 쓸 수 있어요.")
    private Integer stepOrder;

    @NotBlank(message = "화면 이름을 입력해 주세요.")
    @Size(max = 50, message = "화면 이름은 50자까지 쓸 수 있어요.")
    private String screenName;

    @NotBlank(message = "누를 버튼 이름을 입력해 주세요.")
    @Size(max = 50, message = "버튼 이름은 50자까지 쓸 수 있어요.")
    private String targetLabel;

    @Pattern(regexp = "^(top-left|top-right|middle|bottom)?$", message = "위치를 목록에서 골라 주세요.")
    private String position;

    @Size(max = 500, message = "설명은 500자까지 쓸 수 있어요.")
    private String description;

    @Size(max = 300, message = "다른 메뉴는 300자까지 쓸 수 있어요.")
    private String otherMenus;

    // 브라우저는 줄바꿈을 \r\n(2자)으로 보내지만 maxlength는 1자로 센다. LF로 맞춰야 300자 검사가 화면과 같아진다.
    public void setOtherMenus(String otherMenus) {
        this.otherMenus = otherMenus == null ? null : otherMenus.replace("\r\n", "\n").replace('\r', '\n');
    }

    // 화면 명세(ScreenSpec JSON). 있으면 새 그림으로 그린다. 비우면 예전 그림
    @Size(max = 4000, message = "그림 명세는 4000자까지 쓸 수 있어요.")
    private String screenSpecJson;

    // 실제 캡처 이미지(guide_capture) 번호. 승인 때만 들어가고, 관리자 폼 요청의 값은 저장에 쓰지 않는다
    private Long captureId;

    public ScreenSpec getScreenSpec() {
        return ScreenSpec.readOrNull(screenSpecJson);
    }

    public static GuideStepForm from(GuideStep step) {
        GuideStepForm form = new GuideStepForm();
        form.setStepOrder(step.getStepOrder());
        form.setScreenName(step.getScreenName());
        form.setTargetLabel(step.getTargetLabel());
        form.setPosition(step.getPosition());
        form.setDescription(step.getDescription());
        form.setOtherMenus(step.getOtherMenus());
        form.setScreenSpecJson(step.getScreenSpecJson());
        form.setCaptureId(step.getCaptureId());
        return form;
    }

    public List<PhoneRows.PhoneRow> getPhoneRows() {
        return PhoneRows.of(position, targetLabel, otherMenus);
    }
}
