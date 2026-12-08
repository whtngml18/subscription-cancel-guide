package com.whtngml.subscription_cancel_guide.service;

import com.whtngml.subscription_cancel_guide.domain.PaymentRoute;
import com.whtngml.subscription_cancel_guide.dto.GuideStepForm;
import com.whtngml.subscription_cancel_guide.dto.ScreenSpec;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * 결제처 공통 해지 안내 (설계 2026-12-08-guide-picture-design.md 5.1).
 * Google Play 정기 결제 해지 화면은 모든 서비스가 같으므로, 서비스별 안내가 없으면 서비스 이름만 바꿔 보여 준다.
 * 메뉴 이름은 Google Play 고객센터(Android) 기준이고, 공식 문서에 없는 주변 메뉴·위치는 지어내지 않는다.
 */
@Component
public class PlatformRouteGuides {

    /** 화면에 그대로 쓰는 공통 안내 한 벌 */
    public record CommonGuide(PaymentRoute route, String deviceLabel, String title, List<String> instructions,
                              List<GuideStepForm> steps, String caution, String officialUrl, LocalDate verifiedAt) { }

    static final String GOOGLE_PLAY_HELP = "https://support.google.com/googleplay/answer/7018481?hl=ko&co=GENIE.Platform%3DAndroid";
    /** 공식 문서로 경로를 확인한 날. 실기기로 다시 확인하면 바꾼다 */
    static final LocalDate GOOGLE_PLAY_VERIFIED = LocalDate.of(2026, 12, 8);

    public Optional<CommonGuide> cancelGuide(PaymentRoute route, String serviceName) {
        if (route == PaymentRoute.GOOGLE) return Optional.of(googlePlay(serviceName));
        return Optional.empty();
    }

    private CommonGuide googlePlay(String serviceName) {
        // 화면 명세: 공식 문서로 확인된 것(오른쪽 위 프로필 아이콘, 메뉴 이름)만 넣는다. 탭 막대·주변 메뉴는 실기기 확인 후 보강
        List<GuideStepForm> steps = new ArrayList<>();
        steps.add(step(1, "Play 스토어", "프로필 아이콘", "top-right", "Play 스토어 앱을 열고 오른쪽 위 프로필 아이콘을 눌러요.",
                screen("Play 스토어", false, List.of(new ScreenSpec.Action("프로필 아이콘", true)), List.of())));
        steps.add(step(2, "프로필", "결제 및 정기 결제", "middle", "결제 및 정기 결제를 눌러요.",
                screen("프로필", false, List.of(), List.of(target(ScreenSpec.PartKind.ROW, "결제 및 정기 결제")))));
        steps.add(step(3, "결제 및 정기 결제", "정기 결제", "middle", "정기 결제를 눌러요.",
                screen("결제 및 정기 결제", true, List.of(), List.of(target(ScreenSpec.PartKind.ROW, "정기 결제")))));
        steps.add(step(4, "정기 결제", serviceName, "middle", serviceName + objectParticle(serviceName) + " 골라요.",
                screen("정기 결제", true, List.of(), List.of(target(ScreenSpec.PartKind.ROW, serviceName)))));
        steps.add(step(5, serviceName, "정기 결제 취소", "middle", "정기 결제 취소를 누르고, 안내에 따라 취소 이유를 고른 뒤 확인해요.",
                screen(serviceName, true, List.of(), List.of(target(ScreenSpec.PartKind.BUTTON, "정기 결제 취소")))));
        List<String> instructions = steps.stream().map(GuideStepForm::getDescription).toList();
        return new CommonGuide(PaymentRoute.GOOGLE, "안드로이드", "Google Play에서 " + serviceName + " 정기 결제 취소",
                instructions, steps,
                "앱을 지워도 정기 결제는 취소되지 않아요. 취소해도 이미 결제한 기간까지는 계속 이용할 수 있어요.",
                GOOGLE_PLAY_HELP, GOOGLE_PLAY_VERIFIED);
    }

    private static ScreenSpec screen(String title, boolean back, List<ScreenSpec.Action> actions, List<ScreenSpec.Part> parts) {
        return new ScreenSpec(ScreenSpec.Frame.PHONE_ANDROID, ScreenSpec.ScreenType.LIST,
                new ScreenSpec.Header(title, back, actions), parts, null, null);
    }

    /** 위치가 확인되지 않은 누를 곳은 가운데 줄(r2c1)에 둔다 */
    private static ScreenSpec.Part target(ScreenSpec.PartKind kind, String label) {
        return new ScreenSpec.Part(kind, label, "r2c1", true);
    }

    private static GuideStepForm step(int order, String screen, String target, String position, String description, ScreenSpec spec) {
        GuideStepForm form = new GuideStepForm();
        form.setScreenSpecJson(spec.write());
        form.setStepOrder(order);
        form.setScreenName(screen);
        form.setTargetLabel(target);
        form.setPosition(position);
        form.setDescription(description);
        return form;
    }

    /** 목적격 조사: 받침 있으면 을, 없으면 를, 한글이 아니면 을(를) */
    private static String objectParticle(String word) {
        char last = word.isEmpty() ? ' ' : word.charAt(word.length() - 1);
        if (last < 0xAC00 || last > 0xD7A3) return "을(를)";
        return (last - 0xAC00) % 28 == 0 ? "를" : "을";
    }
}
