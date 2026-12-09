package com.whtngml.subscription_cancel_guide.web;

import com.whtngml.subscription_cancel_guide.domain.GuideStep;
import com.whtngml.subscription_cancel_guide.dto.GuideStepForm;
import com.whtngml.subscription_cancel_guide.dto.ScreenSpec;
import com.whtngml.subscription_cancel_guide.repository.GuideStepRepository;
import com.whtngml.subscription_cancel_guide.repository.SubscriptionRepository;
import com.whtngml.subscription_cancel_guide.service.GuideAdminService;
import com.whtngml.subscription_cancel_guide.service.ServiceScreenService;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 관리자 화면 모음: 저장·비교·불러오기·목록 (그림 4단계, 이슈 #97)
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@WithMockUser(roles = "ADMIN")
class AdminServiceScreenTest {

    @Autowired MockMvc mvc;
    @Autowired SubscriptionRepository subscriptions;
    @Autowired GuideAdminService guideAdminService;
    @Autowired GuideStepRepository guideSteps;
    @Autowired ServiceScreenService screens;
    @Autowired EntityManager entityManager;

    private Long netflix() {
        return subscriptions.findBySlug("netflix").orElseThrow().getId();
    }

    private static ScreenSpec account(String... menus) {
        List<ScreenSpec.Part> parts = new java.util.ArrayList<>();
        for (int i = 0; i < menus.length; i++) {
            parts.add(new ScreenSpec.Part(ScreenSpec.PartKind.ROW, menus[i], "r" + (i + 1) + "c1", i == menus.length - 1));
        }
        return new ScreenSpec(ScreenSpec.Frame.PHONE_ANDROID, ScreenSpec.ScreenType.SETTINGS,
                new ScreenSpec.Header("계정 화면", true, List.of()), parts, null, null);
    }

    private Long stepWith(int order, ScreenSpec spec) {
        GuideStepForm form = new GuideStepForm();
        form.setStepOrder(order);
        form.setScreenName("계정 화면");
        form.setTargetLabel(spec == null ? "해지" : spec.targetLabel());
        form.setPosition("middle");
        form.setScreenSpecJson(spec == null ? null : spec.write());
        guideAdminService.createStep(netflix(), form);
        entityManager.flush();
        return guideSteps.findAllBySubscriptionOrderByStepOrderAsc(subscriptions.findById(netflix()).orElseThrow()).stream()
                .filter(step -> step.getStepOrder() == order).findFirst().map(GuideStep::getId).orElseThrow();
    }

    private String stepUrl(Long stepId) {
        return "/admin/guides/" + netflix() + "/steps/" + stepId;
    }

    @Test
    void saveButtonOnlyWhenStepHasSpec() throws Exception {
        Long withSpec = stepWith(31, account("알림", "멤버십 해지"));
        Long without = stepWith(32, null);

        mvc.perform(get(stepUrl(withSpec) + "/edit"))
                .andExpect(content().string(containsString("/save-screen")))
                .andExpect(content().string(containsString("단계를 먼저 저장한 그림이 들어가요")));
        mvc.perform(get(stepUrl(without) + "/edit"))
                .andExpect(content().string(not(containsString("/save-screen"))));
        mvc.perform(get("/admin/guides/{id}/steps/new", netflix()))
                .andExpect(content().string(not(containsString("/save-screen"))));
    }

    @Test
    void saveRedirectsWithMessage() throws Exception {
        Long step = stepWith(31, account("알림", "멤버십 해지"));

        mvc.perform(post(stepUrl(step) + "/save-screen").with(csrf()))
                .andExpect(redirectedUrl(stepUrl(step) + "/edit"))
                .andExpect(flash().attribute("message", "화면 모음에 저장했어요."));
        assertEquals(1, screens.list(netflix()).size());
    }

    @Test
    void conflictShowsBothPictures() throws Exception {
        mvc.perform(post(stepUrl(stepWith(31, account("알림", "멤버십 해지"))) + "/save-screen").with(csrf()));
        Long second = stepWith(32, account("결제", "알림", "멤버십 해지"));

        String html = mvc.perform(post(stepUrl(second) + "/save-screen").with(csrf()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("두 그림을 비교해 보세요")))
                .andExpect(content().string(containsString("name=\"overwrite\"")))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertTrue(html.split("class=\"screen-spec").length - 1 >= 2);

        mvc.perform(post(stepUrl(second) + "/save-screen").param("overwrite", "true").with(csrf()))
                .andExpect(flash().attribute("message", "모음 그림을 바꿨어요."));
        assertEquals(account("결제", "알림", "멤버십 해지"), screens.list(netflix()).getFirst().getSpec());
    }

    @Test
    void forStepReturnsRetargetedJson() throws Exception {
        screens.saveFromStep(netflix(), stepWith(31, account("알림", "멤버십 해지")), false);
        Long screenId = screens.list(netflix()).getFirst().getId();

        String json = mvc.perform(post("/admin/guides/{id}/screens/{screenId}/for-step", netflix(), screenId)
                        .param("targetLabel", "알림").with(csrf()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

        assertEquals("알림", ScreenSpec.read(json).targetLabel());
    }

    @Test
    void otherServiceScreenIs404() throws Exception {
        screens.saveFromStep(netflix(), stepWith(31, account("알림", "멤버십 해지")), false);
        Long screenId = screens.list(netflix()).getFirst().getId();
        Long tving = subscriptions.findBySlug("tving").orElseThrow().getId();

        mvc.perform(post("/admin/guides/{id}/screens/{screenId}/for-step", tving, screenId).param("targetLabel", "알림").with(csrf()))
                .andExpect(status().isNotFound());
        mvc.perform(post("/admin/guides/{id}/screens/{screenId}/delete", tving, screenId).with(csrf()))
                .andExpect(status().isNotFound());
    }

    @Test
    void serviceFormListsAndDeletes() throws Exception {
        mvc.perform(get("/admin/guides/{id}/edit", netflix()))
                .andExpect(content().string(containsString("화면 모음")))
                .andExpect(content().string(containsString("아직 모음에 저장한 화면이 없어요.")));
        screens.saveFromStep(netflix(), stepWith(31, account("알림", "멤버십 해지")), false);
        Long screenId = screens.list(netflix()).getFirst().getId();

        mvc.perform(get("/admin/guides/{id}/edit", netflix()))
                .andExpect(content().string(containsString("계정 화면")))
                .andExpect(content().string(containsString("/screens/" + screenId + "/delete")));
        mvc.perform(post("/admin/guides/{id}/screens/{screenId}/delete", netflix(), screenId).with(csrf()))
                .andExpect(redirectedUrl("/admin/guides/" + netflix() + "/edit"))
                .andExpect(flash().attribute("message", "화면 모음에서 지웠어요."));
        assertTrue(screens.list(netflix()).isEmpty());
    }

    @Test
    void editorHasLoaderWhenCollectionExists() throws Exception {
        Long step = stepWith(31, account("알림", "멤버십 해지"));
        mvc.perform(get(stepUrl(step) + "/edit")).andExpect(content().string(not(containsString("data-spec-load"))));

        screens.saveFromStep(netflix(), step, false);

        mvc.perform(get(stepUrl(step) + "/edit"))
                .andExpect(content().string(containsString("data-spec-load")))
                .andExpect(content().string(containsString("/for-step")));
    }

    @Test
    @WithMockUser(roles = "USER")
    void collectionIsAdminOnly() throws Exception {
        mvc.perform(post("/admin/guides/{id}/steps/1/save-screen", netflix()).with(csrf()))
                .andExpect(status().isForbidden());
    }
}
