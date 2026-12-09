package com.whtngml.subscription_cancel_guide.web;

import com.whtngml.subscription_cancel_guide.domain.GuideStep;
import com.whtngml.subscription_cancel_guide.domain.Subscription;
import com.whtngml.subscription_cancel_guide.dto.ScreenSpec;
import com.whtngml.subscription_cancel_guide.repository.GuideStepRepository;
import com.whtngml.subscription_cancel_guide.repository.SubscriptionRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 관리자 단계 그림 편집기 (그림 3c, 이슈 #95)
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@WithMockUser(roles = "ADMIN")
class AdminStepSpecEditorTest {

    @Autowired MockMvc mvc;
    @Autowired SubscriptionRepository subscriptionRepository;
    @Autowired GuideStepRepository guideStepRepository;
    @Autowired EntityManager entityManager;

    private static final ScreenSpec SPEC = new ScreenSpec(ScreenSpec.Frame.PHONE_IOS, ScreenSpec.ScreenType.SETTINGS,
            new ScreenSpec.Header("계정", true, List.of()),
            List.of(new ScreenSpec.Part(ScreenSpec.PartKind.ROW, "알림", "r1c1", false),
                    new ScreenSpec.Part(ScreenSpec.PartKind.BUTTON, "멤버십 해지", "r3c2", true)),
            new ScreenSpec.TabBar(List.of("홈", "MY"), "MY", null), null);

    private Subscription netflix() {
        return subscriptionRepository.findBySlug("netflix").orElseThrow();
    }

    private MockHttpServletRequestBuilder newStep(String targetLabel, String specJson) {
        MockHttpServletRequestBuilder request = post("/admin/guides/{id}/steps/new", netflix().getId())
                .param("stepOrder", "9")
                .param("screenName", "계정")
                .param("targetLabel", targetLabel)
                .param("position", "middle")
                .with(csrf());
        if (specJson != null) request.param("screenSpecJson", specJson);
        return request;
    }

    private Optional<GuideStep> stepNine() {
        entityManager.flush();
        entityManager.clear();
        return guideStepRepository.findAllBySubscriptionOrderByStepOrderAsc(netflix()).stream()
                .filter(step -> step.getStepOrder() == 9).findFirst();
    }

    @Test
    void savesValidSpec() throws Exception {
        mvc.perform(newStep("멤버십 해지", SPEC.write()))
                .andExpect(redirectedUrl("/admin/guides/" + netflix().getId() + "/edit"));

        assertEquals(SPEC, stepNine().orElseThrow().getScreenSpec());
    }

    @Test
    void rejectsInvalidSpecAndKeepsInput() throws Exception {
        String broken = "{\"header\":{\"title\":\"계정\"},\"parts\":[]}";
        mvc.perform(newStep("멤버십 해지", broken))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("누를 곳은 정확히 하나여야 해요.")))
                .andExpect(content().string(containsString("&quot;parts&quot;:[]")));

        assertTrue(stepNine().isEmpty());
    }

    @Test
    void rejectsSpecWhoseTargetDiffersFromStepTarget() throws Exception {
        mvc.perform(newStep("구독 취소", SPEC.write()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("그림의 누를 곳(멤버십 해지)이 누를 버튼(구독 취소)과 달라요.")));

        assertTrue(stepNine().isEmpty());
    }

    @Test
    void editingCanKeepChangeOrRemoveSpec() throws Exception {
        mvc.perform(newStep("멤버십 해지", SPEC.write()));
        GuideStep step = stepNine().orElseThrow();
        String editUrl = "/admin/guides/" + netflix().getId() + "/steps/" + step.getId() + "/edit";

        // 화면 이름만 고치고 그림은 그대로 보내면 유지된다
        mvc.perform(post(editUrl).param("stepOrder", "9").param("screenName", "내 계정").param("targetLabel", "멤버십 해지")
                .param("position", "middle").param("screenSpecJson", SPEC.write()).with(csrf()));
        assertEquals(SPEC, stepNine().orElseThrow().getScreenSpec());

        // 그림을 비우면(예전 그림) 명세를 지운다
        mvc.perform(post(editUrl).param("stepOrder", "9").param("screenName", "내 계정").param("targetLabel", "멤버십 해지")
                .param("position", "middle").param("screenSpecJson", "").with(csrf()));
        assertNull(stepNine().orElseThrow().getScreenSpecJson());
    }

    @Test
    void editFormShowsEditorWithStoredSpec() throws Exception {
        mvc.perform(newStep("멤버십 해지", SPEC.write()));
        GuideStep step = stepNine().orElseThrow();

        mvc.perform(get("/admin/guides/{id}/steps/{stepId}/edit", netflix().getId(), step.getId()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("id=\"specEditor\"")))
                .andExpect(content().string(containsString("&quot;r3c2&quot;")))
                .andExpect(content().string(containsString("screen-spec")))
                .andExpect(content().string(containsString("/js/step-spec-editor.js")));
    }

    @Test
    void previewRendersPictureOrError() throws Exception {
        String url = "/admin/guides/" + netflix().getId() + "/steps/preview";
        mvc.perform(post(url).param("screenSpecJson", SPEC.write()).param("targetLabel", "멤버십 해지").with(csrf()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("screen-spec")))
                .andExpect(content().string(containsString("frame-phone_ios")))
                .andExpect(content().string(not(containsString("<html"))));

        mvc.perform(post(url).param("screenSpecJson", "{\"header\":{\"title\":\"\"}}").param("targetLabel", "x").with(csrf()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("화면 제목을 입력해 주세요.")))
                .andExpect(content().string(not(containsString("screen-spec"))));

        // 그림은 그리되, 누를 곳이 단계와 다르면 저장 전에 알려 준다
        mvc.perform(post(url).param("screenSpecJson", SPEC.write()).param("targetLabel", "구독 취소").with(csrf()))
                .andExpect(content().string(containsString("screen-spec")))
                .andExpect(content().string(containsString("그림의 누를 곳(멤버십 해지)이 누를 버튼(구독 취소)과 달라요.")));
    }

    @Test
    void defaultSpecComesFromStepValues() throws Exception {
        String json = mvc.perform(post("/admin/guides/{id}/steps/default-spec", netflix().getId())
                        .param("screenName", "홈").param("targetLabel", "프로필").param("position", "top-right")
                        .param("otherMenus", "추천\n인기").with(csrf()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);

        assertEquals(ScreenSpec.fromStep("홈", "프로필", "top-right", List.of("추천", "인기"), ScreenSpec.Frame.PHONE_ANDROID),
                ScreenSpec.read(json));
    }

    @Test
    @WithMockUser(roles = "USER")
    void previewIsAdminOnly() throws Exception {
        mvc.perform(post("/admin/guides/{id}/steps/preview", netflix().getId()).param("screenSpecJson", SPEC.write()).with(csrf()))
                .andExpect(status().isForbidden());
    }
}
