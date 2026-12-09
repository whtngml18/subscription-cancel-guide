package com.whtngml.subscription_cancel_guide.service;

import com.whtngml.subscription_cancel_guide.domain.GuideStep;
import com.whtngml.subscription_cancel_guide.dto.GuideStepForm;
import com.whtngml.subscription_cancel_guide.dto.ScreenSpec;
import com.whtngml.subscription_cancel_guide.repository.GuideStepRepository;
import com.whtngml.subscription_cancel_guide.repository.ServiceScreenRepository;
import com.whtngml.subscription_cancel_guide.repository.SubscriptionRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

// 서비스 화면 모음 (그림 4단계, 설계 2026-12-09-service-screen-collection-design.md)
@SpringBootTest
@Transactional
class ServiceScreenServiceTest {

    @Autowired ServiceScreenService service;
    @Autowired ServiceScreenRepository screens;
    @Autowired GuideAdminService guideAdminService;
    @Autowired GuideStepRepository guideSteps;
    @Autowired SubscriptionRepository subscriptions;
    @Autowired EntityManager entityManager;

    private Long netflix() {
        return subscriptions.findBySlug("netflix").orElseThrow().getId();
    }

    private static ScreenSpec account(ScreenSpec.Frame frame, String... menus) {
        List<ScreenSpec.Part> parts = new java.util.ArrayList<>();
        for (int i = 0; i < menus.length; i++) {
            parts.add(new ScreenSpec.Part(ScreenSpec.PartKind.ROW, menus[i], "r" + (i + 1) + "c1", i == menus.length - 1));
        }
        return new ScreenSpec(frame, ScreenSpec.ScreenType.SETTINGS, new ScreenSpec.Header("계정", true, List.of()), parts, null, null);
    }

    // 명세가 있는 단계를 만들고 단계 번호를 돌려준다
    private Long stepWith(int order, ScreenSpec spec) {
        GuideStepForm form = new GuideStepForm();
        form.setStepOrder(order);
        form.setScreenName("계정");
        form.setTargetLabel(spec == null ? "해지" : spec.targetLabel());
        form.setPosition("middle");
        form.setScreenSpecJson(spec == null ? null : spec.write());
        guideAdminService.createStep(netflix(), form);
        entityManager.flush();
        return guideSteps.findAllBySubscriptionOrderByStepOrderAsc(subscriptions.findById(netflix()).orElseThrow()).stream()
                .filter(step -> step.getStepOrder() == order).findFirst().map(GuideStep::getId).orElseThrow();
    }

    @Test
    void savesNewScreen() {
        ScreenSpec spec = account(ScreenSpec.Frame.PHONE_ANDROID, "알림", "멤버십 해지");
        var result = service.saveFromStep(netflix(), stepWith(31, spec), false);

        assertEquals(ServiceScreenService.Status.SAVED, result.status());
        var list = service.list(netflix());
        assertEquals(1, list.size());
        assertEquals("계정", list.getFirst().getName());
        assertEquals(ScreenSpec.Frame.PHONE_ANDROID, list.getFirst().getFrame());
        assertEquals(spec, list.getFirst().getSpec());
    }

    @Test
    void sameSpecIsSame() {
        Long step = stepWith(31, account(ScreenSpec.Frame.PHONE_ANDROID, "알림", "멤버십 해지"));
        service.saveFromStep(netflix(), step, false);

        var result = service.saveFromStep(netflix(), step, false);

        assertEquals(ServiceScreenService.Status.SAME, result.status());
        assertEquals(1, service.list(netflix()).size());
        assertEquals(LocalDate.now(ZoneId.of("Asia/Seoul")), service.list(netflix()).getFirst().getSavedAt());
    }

    @Test
    void differentSpecIsConflictUntilOverwrite() {
        ScreenSpec old = account(ScreenSpec.Frame.PHONE_ANDROID, "알림", "멤버십 해지");
        ScreenSpec incoming = account(ScreenSpec.Frame.PHONE_ANDROID, "결제", "알림", "멤버십 해지");
        service.saveFromStep(netflix(), stepWith(31, old), false);
        Long second = stepWith(32, incoming);

        var conflict = service.saveFromStep(netflix(), second, false);
        assertEquals(ServiceScreenService.Status.CONFLICT, conflict.status());
        assertEquals(old, conflict.existing());
        assertEquals(incoming, conflict.incoming());
        assertEquals(old, service.list(netflix()).getFirst().getSpec());

        var replaced = service.saveFromStep(netflix(), second, true);
        assertEquals(ServiceScreenService.Status.REPLACED, replaced.status());
        assertEquals(incoming, service.list(netflix()).getFirst().getSpec());
    }

    @Test
    void keepsFramesSeparate() {
        service.saveFromStep(netflix(), stepWith(31, account(ScreenSpec.Frame.PHONE_ANDROID, "멤버십 해지")), false);
        service.saveFromStep(netflix(), stepWith(32, account(ScreenSpec.Frame.PHONE_IOS, "멤버십 해지")), false);

        assertEquals(2, service.list(netflix()).size());
    }

    @Test
    void stepWithoutSpecIsRejected() {
        Long step = stepWith(31, null);

        var error = assertThrows(ResponseStatusException.class, () -> service.saveFromStep(netflix(), step, false));
        assertEquals(HttpStatus.BAD_REQUEST, error.getStatusCode());
    }

    @Test
    void matchRetargetsOrEmpty() {
        service.saveFromStep(netflix(), stepWith(31, account(ScreenSpec.Frame.PHONE_ANDROID, "알림", "멤버십 해지")), false);

        assertEquals("알림", service.match(netflix(), ScreenSpec.Frame.PHONE_ANDROID, " 계정 ", "알림").orElseThrow().targetLabel());
        assertTrue(service.match(netflix(), ScreenSpec.Frame.PHONE_ANDROID, "계정", "구독 취소").isEmpty());
        assertTrue(service.match(netflix(), ScreenSpec.Frame.PHONE_IOS, "계정", "알림").isEmpty());
        assertTrue(service.match(netflix(), ScreenSpec.Frame.PHONE_ANDROID, "프로필", "알림").isEmpty());
    }

    @Test
    void forStepRetargetsOrKeepsAndChecksService() {
        service.saveFromStep(netflix(), stepWith(31, account(ScreenSpec.Frame.PHONE_ANDROID, "알림", "멤버십 해지")), false);
        Long screenId = service.list(netflix()).getFirst().getId();

        assertEquals("알림", service.forStep(netflix(), screenId, "알림").targetLabel());
        assertEquals("멤버십 해지", service.forStep(netflix(), screenId, "없는 버튼").targetLabel());
        Long other = subscriptions.findBySlug("tving").orElseThrow().getId();
        var error = assertThrows(ResponseStatusException.class, () -> service.forStep(other, screenId, "알림"));
        assertEquals(HttpStatus.NOT_FOUND, error.getStatusCode());
        assertThrows(ResponseStatusException.class, () -> service.delete(other, screenId));
    }

    @Test
    void brokenStoredSpecIsSkipped() {
        service.saveFromStep(netflix(), stepWith(31, account(ScreenSpec.Frame.PHONE_ANDROID, "알림", "멤버십 해지")), false);
        entityManager.flush();
        entityManager.createNativeQuery("UPDATE service_screen SET spec_json = '{\"header\":{}}'").executeUpdate();
        entityManager.clear();

        assertTrue(service.list(netflix()).isEmpty());
        assertTrue(service.match(netflix(), ScreenSpec.Frame.PHONE_ANDROID, "계정", "알림").isEmpty());
    }

    @Test
    void deleteRemovesScreen() {
        service.saveFromStep(netflix(), stepWith(31, account(ScreenSpec.Frame.PHONE_ANDROID, "멤버십 해지")), false);

        service.delete(netflix(), service.list(netflix()).getFirst().getId());

        assertTrue(service.list(netflix()).isEmpty());
    }

    @Test
    void deletingServiceDeletesScreens() {
        service.saveFromStep(netflix(), stepWith(31, account(ScreenSpec.Frame.PHONE_ANDROID, "멤버십 해지")), false);
        Long id = netflix();

        guideAdminService.deleteSubscription(id);
        entityManager.flush();

        assertEquals(0, screens.count());
    }

    @Test
    void brokenStoredSpecIsReplacedOnSave() {
        // 저장된 모음 그림이 나중에 검사에 걸리면 목록에서 안 보여 지울 수 없으므로, 다시 저장할 때 바꾼다 (최종 리뷰)
        ScreenSpec spec = account(ScreenSpec.Frame.PHONE_ANDROID, "알림", "멤버십 해지");
        Long step = stepWith(31, spec);
        service.saveFromStep(netflix(), step, false);
        entityManager.flush();
        entityManager.createNativeQuery("UPDATE service_screen SET spec_json = '{\"header\":{}}'").executeUpdate();
        entityManager.clear();

        var result = service.saveFromStep(netflix(), step, false);

        assertEquals(ServiceScreenService.Status.REPLACED, result.status());
        assertEquals(spec, service.list(netflix()).getFirst().getSpec());
    }
}
