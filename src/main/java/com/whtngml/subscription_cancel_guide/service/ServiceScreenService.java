package com.whtngml.subscription_cancel_guide.service;

import com.whtngml.subscription_cancel_guide.domain.ServiceScreen;
import com.whtngml.subscription_cancel_guide.dto.ScreenSpec;
import com.whtngml.subscription_cancel_guide.repository.ServiceScreenRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

/**
 * 서비스 화면 모음 (설계 2026-12-09-service-screen-collection-design.md).
 * 관리자가 고를 때만 저장하고, 편집기 불러오기와 [그림 만들기]에서 이름으로 맞춰 다시 쓴다. AI에는 보내지 않는다.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ServiceScreenService {

    public enum Status { SAVED, SAME, CONFLICT, REPLACED }

    /** CONFLICT일 때 existing(지금 모음)과 incoming(새 그림)을 나란히 보여 준다 */
    public record SaveResult(Status status, ScreenSpec existing, ScreenSpec incoming) { }

    private final ServiceScreenRepository screens;
    private final GuideAdminService guideAdminService;

    /** DB에 저장된 단계 명세를 모음에 넣는다. 같은 화면이 다르면 overwrite일 때만 바꾼다 */
    @Transactional
    public SaveResult saveFromStep(Long subscriptionId, Long stepId, boolean overwrite) {
        ScreenSpec incoming = guideAdminService.getStep(subscriptionId, stepId).getScreenSpec();
        if (incoming == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "이 단계에는 화면 명세 그림이 없어요.");
        }
        LocalDate today = LocalDate.now(ZoneId.of("Asia/Seoul"));
        Optional<ServiceScreen> found = screens.findBySubscription_IdAndFrameAndName(subscriptionId, incoming.frame(),
                incoming.header().title());
        if (found.isEmpty()) {
            screens.save(new ServiceScreen(guideAdminService.getSubscription(subscriptionId), incoming, today));
            return new SaveResult(Status.SAVED, null, incoming);
        }
        ServiceScreen screen = found.get();
        ScreenSpec existing = screen.getSpec();
        if (incoming.equals(existing)) {
            screen.replace(incoming, today);
            return new SaveResult(Status.SAME, existing, incoming);
        }
        // 지금 모음 그림이 검사에 걸리면(형식이 바뀐 경우) 비교할 수도, 목록에서 지울 수도 없으므로 바로 바꾼다
        if (!overwrite && existing != null) {
            return new SaveResult(Status.CONFLICT, existing, incoming);
        }
        screen.replace(incoming, today);
        return new SaveResult(Status.REPLACED, existing, incoming);
    }

    /** 검사를 통과한 화면만 (기기 틀·이름 순) */
    public List<ServiceScreen> list(Long subscriptionId) {
        return screens.findAllBySubscription_IdOrderByFrameAscNameAsc(subscriptionId).stream()
                .filter(screen -> screen.getSpec() != null).toList();
    }

    @Transactional
    public void delete(Long subscriptionId, Long screenId) {
        screens.delete(get(subscriptionId, screenId));
    }

    /** 편집기 불러오기: 누를 곳을 단계 버튼으로 옮길 수 있으면 옮기고, 없으면 모음 그대로 (저장 검사가 막는다) */
    public ScreenSpec forStep(Long subscriptionId, Long screenId, String targetLabel) {
        ScreenSpec spec = get(subscriptionId, screenId).getSpec();
        if (spec == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        return spec.retarget(targetLabel).orElse(spec);
    }

    /** [그림 만들기]: 같은 틀·같은 이름 화면에 누를 버튼이 있으면 누를 곳을 옮긴 모음 그림 */
    public Optional<ScreenSpec> match(Long subscriptionId, ScreenSpec.Frame frame, String screenName, String target) {
        if (screenName == null) return Optional.empty();
        return screens.findBySubscription_IdAndFrameAndName(subscriptionId, frame, screenName.strip())
                .map(ServiceScreen::getSpec)
                .flatMap(spec -> spec.retarget(target));
    }

    private ServiceScreen get(Long subscriptionId, Long screenId) {
        return screens.findByIdAndSubscription_Id(screenId, subscriptionId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }
}
