package com.whtngml.subscription_cancel_guide.web;

import com.whtngml.subscription_cancel_guide.ai.StepParseException;
import com.whtngml.subscription_cancel_guide.ai.StepParser;
import com.whtngml.subscription_cancel_guide.domain.CancelChannel;
import com.whtngml.subscription_cancel_guide.domain.GuideDevice;
import com.whtngml.subscription_cancel_guide.domain.GuideMode;
import com.whtngml.subscription_cancel_guide.domain.PaymentRoute;
import com.whtngml.subscription_cancel_guide.domain.Submission;
import com.whtngml.subscription_cancel_guide.domain.SubmissionScreenshot;
import com.whtngml.subscription_cancel_guide.dto.AiStep;
import com.whtngml.subscription_cancel_guide.dto.AiStepsResult;
import com.whtngml.subscription_cancel_guide.dto.ScreenSpec;
import com.whtngml.subscription_cancel_guide.repository.SubmissionRepository;
import com.whtngml.subscription_cancel_guide.repository.SubmissionScreenshotRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Set;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 해지 안내 그림은 사용자 미리보기 대신 관리자 검토 화면에서 만든다 (설계 2026-12-08-guide-picture-design.md 3장)
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AdminPictureGenerationTest {

    @Autowired MockMvc mvc;
    @Autowired SubmissionRepository submissions;
    @Autowired SubmissionScreenshotRepository screenshots;
    @MockitoBean StepParser parser;
    @Autowired com.whtngml.subscription_cancel_guide.mask.ScreenshotMasker masker;
    @Autowired com.whtngml.subscription_cancel_guide.ai.AiStepsJson aiStepsJson;
    @Autowired com.whtngml.subscription_cancel_guide.service.SubmissionService submissionService;
    @Autowired com.whtngml.subscription_cancel_guide.repository.SubscriptionRepository subscriptionRepository;
    @Autowired com.whtngml.subscription_cancel_guide.repository.GuideStepRepository guideSteps;
    @Autowired com.whtngml.subscription_cancel_guide.repository.PaymentGuideRepository paymentGuides;
    @Autowired com.whtngml.subscription_cancel_guide.service.GuideAdminService guideAdminService;
    @Autowired jakarta.persistence.EntityManager entityManager;
    @Autowired com.whtngml.subscription_cancel_guide.service.PaymentGuideService paymentGuideService;
    @Autowired com.whtngml.subscription_cancel_guide.repository.ServiceScreenRepository serviceScreens;

    private Submission pending() {
        Submission submission = submissions.save(new Submission("그림 테스트", "홈에서 오른쪽 위 프로필을 눌러요.\n멤버십 해지를 눌러요.",
                null, Set.of(CancelChannel.APP), null, null));
        submission.recordGuideContext(GuideMode.CANCEL, PaymentRoute.WEBSITE, GuideDevice.ANDROID, null);
        return submission;
    }

    private static AiStepsResult twoSteps() {
        return new AiStepsResult("그림 테스트", List.of(
                new AiStep(1, "홈", "프로필", "top-right", List.of(), null, null),
                new AiStep(2, "프로필", "멤버십 해지", "middle", List.of("알림"), null, null)));
    }

    @Test
    void submitPageHasNoAiPreview() throws Exception {
        when(parser.isAvailable()).thenReturn(true);
        mvc.perform(get("/submit"))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("/submit/preview"))))
                .andExpect(content().string(not(containsString("AI 안내 그림 미리보기"))));
        mvc.perform(post("/submit/preview").with(csrf()).param("serviceName", "x").param("rawText", "설정에서 해지를 눌러요 열 글자"))
                .andExpect(status().is4xxClientError());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void adminGeneratesPictureFromTextAndContext() throws Exception {
        when(parser.isAvailable()).thenReturn(true);
        when(parser.parse(anyString(), anyString(), anyList())).thenReturn(twoSteps());
        Submission submission = pending();

        mvc.perform(get("/admin/submissions/{id}", submission.getId()))
                .andExpect(content().string(containsString("그림 만들기")));
        mvc.perform(post("/admin/submissions/{id}/ai-steps", submission.getId()).with(csrf()))
                .andExpect(redirectedUrl("/admin/submissions/" + submission.getId()))
                .andExpect(flash().attributeExists("message"));

        assertNotNull(submissions.findById(submission.getId()).orElseThrow().getAiStepsJson());
        // AI에는 제보 환경(해지 방법 / 공식 웹사이트 / 안드로이드)을 글 앞에 붙여 보낸다
        verify(parser).parse(eq("그림 테스트"), org.mockito.ArgumentMatchers.startsWith("[제보 환경: "), eq(List.of()));
        mvc.perform(get("/admin/submissions/{id}", submission.getId()))
                .andExpect(content().string(containsString("멤버십 해지")))
                .andExpect(content().string(containsString("다시 만들기")));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void attachedScreenshotsAreSentInOrder() throws Exception {
        when(parser.isAvailable()).thenReturn(true);
        when(parser.parse(anyString(), anyString(), anyList())).thenReturn(twoSteps());
        Submission submission = pending();
        doneCapture(submission, 2);
        doneCapture(submission, 1);

        mvc.perform(post("/admin/submissions/{id}/ai-steps", submission.getId()).with(csrf()));

        byte[] first = masker.maskedImage(submission.getId(), 1);
        byte[] second = masker.maskedImage(submission.getId(), 2);
        verify(parser).parse(anyString(), anyString(), org.mockito.ArgumentMatchers.argThat(images ->
                images.size() == 2 && java.util.Arrays.equals(images.get(0), first)
                        && java.util.Arrays.equals(images.get(1), second)));
    }

    // 가림이 끝난 캡처만 AI로 보낸다. AI가 돌려준 캡처 번호(보낸 목록 안 순서)는 원래 순서 번호로 바꾼다
    @Test
    @WithMockUser(roles = "ADMIN")
    void sendsOnlyMaskedDoneScreenshots() throws Exception {
        when(parser.isAvailable()).thenReturn(true);
        when(parser.parse(anyString(), anyString(), anyList())).thenReturn(new AiStepsResult("그림 테스트", List.of(
                new AiStep(1, "홈", "프로필", "top-right", List.of(), 2, null))));
        Submission submission = pending();
        doneCapture(submission, 1);
        screenshots.save(new SubmissionScreenshot(submission, 2, jpeg(2)));
        doneCapture(submission, 3);

        mvc.perform(post("/admin/submissions/{id}/ai-steps", submission.getId()).with(csrf()))
                .andExpect(flash().attribute("message", containsString("가리기가 끝나지 않은 캡처 1장은 빼고 만들었어요.")));

        byte[] first = masker.maskedImage(submission.getId(), 1);
        byte[] third = masker.maskedImage(submission.getId(), 3);
        verify(parser).parse(anyString(), anyString(), org.mockito.ArgumentMatchers.argThat(images ->
                images.size() == 2 && java.util.Arrays.equals(images.get(0), first)
                        && java.util.Arrays.equals(images.get(1), third)));
        assertEquals(3, submissionService.getReviewSteps(submission).getFirst().image());
    }

    private static byte[] jpeg(int order) {
        try {
            var image = new java.awt.image.BufferedImage(40, 60, java.awt.image.BufferedImage.TYPE_INT_RGB);
            var graphics = image.createGraphics();
            graphics.setColor(new java.awt.Color(order * 60, 80, 120));
            graphics.fillRect(0, 0, 40, 60);
            graphics.dispose();
            var output = new java.io.ByteArrayOutputStream();
            javax.imageio.ImageIO.write(image, "jpeg", output);
            return output.toByteArray();
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
    }

    // 자동 가리기가 끝난(DONE, 네모 없음) 진짜 JPEG 캡처
    private void doneCapture(Submission submission, int order) {
        SubmissionScreenshot screenshot = new SubmissionScreenshot(submission, order, jpeg(order));
        screenshot.markMasked("[]");
        screenshots.save(screenshot);
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void failureKeepsPreviousStepsAndShowsReason() throws Exception {
        when(parser.isAvailable()).thenReturn(true);
        when(parser.parse(anyString(), anyString(), anyList())).thenThrow(new StepParseException("AI 응답을 읽지 못했어요."));
        Submission submission = pending();

        mvc.perform(post("/admin/submissions/{id}/ai-steps", submission.getId()).with(csrf()))
                .andExpect(flash().attribute("error", "AI 응답을 읽지 못했어요."));
        assertNull(submissions.findById(submission.getId()).orElseThrow().getAiStepsJson());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void buttonHiddenWithoutAi() throws Exception {
        when(parser.isAvailable()).thenReturn(false);
        Submission submission = pending();
        mvc.perform(get("/admin/submissions/{id}", submission.getId()))
                .andExpect(content().string(not(containsString("그림 만들기"))));
        mvc.perform(post("/admin/submissions/{id}/ai-steps", submission.getId()).with(csrf()))
                .andExpect(flash().attributeExists("error"));
        assertTrue(submissions.findById(submission.getId()).orElseThrow().getAiStepsJson() == null);
        assertEquals(0, screenshots.findOrders(submission.getId()).size());
    }

    @Test
    void regularUsersCannotGenerate() throws Exception {
        Submission submission = pending();
        mvc.perform(post("/admin/submissions/{id}/ai-steps", submission.getId()).with(csrf()))
                .andExpect(redirectedUrl("/admin/login"));
    }

    // ---------- 그림 3b: 단계마다 화면 명세(spec) ----------

    private List<ScreenSpec> storedSpecs(Submission submission) {
        String json = submissions.findById(submission.getId()).orElseThrow().getAiStepsJson();
        return aiStepsJson.read(json, 5).steps().stream().map(AiStep::spec).toList();
    }

    private static ScreenSpec aiSpec(String target) {
        return new ScreenSpec(ScreenSpec.Frame.PC_WEB, ScreenSpec.ScreenType.SETTINGS, new ScreenSpec.Header("프로필", true, List.of()),
                List.of(new ScreenSpec.Part(ScreenSpec.PartKind.BUTTON, target, "r3c2", true)), null, null);
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void serverBuildsDefaultSpecsWithDeviceFrame() throws Exception {
        when(parser.isAvailable()).thenReturn(true);
        when(parser.parse(anyString(), anyString(), anyList())).thenReturn(twoSteps());
        Submission submission = pending();

        mvc.perform(post("/admin/submissions/{id}/ai-steps", submission.getId()).with(csrf()));

        List<ScreenSpec> specs = storedSpecs(submission);
        assertEquals(ScreenSpec.fromStep("홈", "프로필", "top-right", List.of(), ScreenSpec.Frame.PHONE_ANDROID), specs.get(0));
        assertEquals(ScreenSpec.fromStep("프로필", "멤버십 해지", "middle", List.of("알림"), ScreenSpec.Frame.PHONE_ANDROID), specs.get(1));
        // 검토 화면도 새 그림으로 그린다
        mvc.perform(get("/admin/submissions/{id}", submission.getId()))
                .andExpect(content().string(containsString("screen-spec")))
                .andExpect(content().string(containsString("frame-phone_android")));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void aiSpecIsKeptWithScreenshotsAndMatchingTarget() throws Exception {
        when(parser.isAvailable()).thenReturn(true);
        when(parser.parse(anyString(), anyString(), anyList())).thenReturn(new AiStepsResult("그림 테스트", List.of(
                new AiStep(1, "홈", "프로필", "top-right", List.of(), 1, null, aiSpec("다른 버튼")),
                new AiStep(2, "프로필", "멤버십 해지", "middle", List.of(), 2, null, aiSpec("멤버십 해지")))));
        Submission submission = pending();
        submission.recordGuideContext(GuideMode.CANCEL, PaymentRoute.WEBSITE, GuideDevice.IOS, null);
        doneCapture(submission, 1);
        doneCapture(submission, 2);

        mvc.perform(post("/admin/submissions/{id}/ai-steps", submission.getId()).with(csrf()));

        List<ScreenSpec> specs = storedSpecs(submission);
        // 글의 버튼과 다른 명세는 버리고 기본 그림, 맞는 명세는 쓰되 기기 틀은 제보 환경을 따른다
        assertEquals(ScreenSpec.fromStep("홈", "프로필", "top-right", List.of(), ScreenSpec.Frame.PHONE_IOS), specs.get(0));
        ScreenSpec expected = aiSpec("멤버십 해지");
        assertEquals(new ScreenSpec(ScreenSpec.Frame.PHONE_IOS, expected.screenType(), expected.header(), expected.parts(), null, null), specs.get(1));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void aiSpecWithoutScreenshotsIsReplacedByDefault() throws Exception {
        when(parser.isAvailable()).thenReturn(true);
        when(parser.parse(anyString(), anyString(), anyList())).thenReturn(new AiStepsResult("그림 테스트", List.of(
                new AiStep(1, "프로필", "멤버십 해지", "middle", List.of(), null, null, aiSpec("멤버십 해지")))));
        Submission submission = submissions.save(new Submission("그림 테스트", "프로필에서 멤버십 해지를 눌러요.",
                null, Set.of(CancelChannel.APP), null, null));

        mvc.perform(post("/admin/submissions/{id}/ai-steps", submission.getId()).with(csrf()));

        assertEquals(List.of(ScreenSpec.fromStep("프로필", "멤버십 해지", "middle", List.of(), ScreenSpec.Frame.PHONE_ANDROID)),
                storedSpecs(submission));
    }

    @Test
    void approvalSavesSpecsOnGuideSteps() {
        when(parser.isAvailable()).thenReturn(true);
        when(parser.parse(anyString(), anyString(), anyList())).thenReturn(new AiStepsResult("넷플릭스", List.of(
                new AiStep(1, "홈", "프로필", "top-right", List.of(), null, null))));
        Submission submission = submissions.save(new Submission("넷플릭스", "홈 오른쪽 위 프로필을 눌러요.",
                null, Set.of(CancelChannel.APP), null, null));
        submissionService.generatePicture(submission.getId());

        Long subscriptionId = submissionService.approveToExisting(submission.getId(), true, false, false).subscriptionId();

        var steps = guideSteps.findAllBySubscriptionOrderByStepOrderAsc(subscriptionRepository.findById(subscriptionId).orElseThrow());
        assertEquals(ScreenSpec.fromStep("홈", "프로필", "top-right", List.of(), ScreenSpec.Frame.PHONE_ANDROID), steps.getFirst().getScreenSpec());
    }

    @Test
    void paymentGuideReportKeepsSpecs() {
        when(parser.isAvailable()).thenReturn(true);
        when(parser.parse(anyString(), anyString(), anyList())).thenReturn(twoSteps());
        Submission submission = submissions.save(new Submission("넷플릭스", "홈에서 오른쪽 위 프로필을 눌러요.",
                null, Set.of(CancelChannel.APP), null, null));
        submission.recordGuideContext(GuideMode.CANCEL, PaymentRoute.WEBSITE, GuideDevice.DESKTOP, null);
        submissionService.generatePicture(submission.getId());

        Long subscriptionId = submissionService.approveToExisting(submission.getId(), true, false, false).subscriptionId();

        String json = paymentGuides.findAllBySubscription_IdOrderByRouteAscModeAscIdAsc(subscriptionId).stream()
                .filter(guide -> guide.getDevice() == GuideDevice.DESKTOP).findFirst().orElseThrow().getIllustrationJson();
        assertEquals(ScreenSpec.Frame.PC_WEB, aiStepsJson.read(json).steps().getFirst().spec().frame());
    }

    @Test
    void stepSaveKeepsOnlyValidSpecAndFormCarriesIt() {
        Long netflix = subscriptionRepository.findBySlug("netflix").orElseThrow().getId();
        var valid = new AiStep(1, "홈", "프로필", "top-right", List.of(), null, null,
                ScreenSpec.fromStep("홈", "프로필", "top-right", List.of(), ScreenSpec.Frame.PHONE_ANDROID)).toForm();
        var broken = new AiStep(2, "계정", "해지", "middle", List.of(), null, null).toForm();
        broken.setScreenSpecJson("{\"header\":{\"title\":\"계정\"}}");
        guideAdminService.replaceSteps(netflix, List.of(valid, broken));

        var steps = guideSteps.findAllBySubscriptionOrderByStepOrderAsc(subscriptionRepository.findById(netflix).orElseThrow());
        assertNotNull(steps.get(0).getScreenSpecJson());
        assertNull(steps.get(1).getScreenSpecJson());

        // 단계 폼은 그림 명세를 함께 보낸다: 보낸 명세를 저장하고, 비우면 지운다
        var same = com.whtngml.subscription_cancel_guide.dto.GuideStepForm.from(steps.get(0));
        same.setDescription("설명만 바꿈");
        guideAdminService.updateStep(netflix, steps.get(0).getId(), same);
        assertNotNull(steps.get(0).getScreenSpecJson());
        var cleared = com.whtngml.subscription_cancel_guide.dto.GuideStepForm.from(steps.get(0));
        cleared.setScreenSpecJson("");
        guideAdminService.updateStep(netflix, steps.get(0).getId(), cleared);
        assertNull(steps.get(0).getScreenSpecJson());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void aiSpecNeedsItsOwnCapture() throws Exception {
        when(parser.isAvailable()).thenReturn(true);
        // 실제 Gemini가 캡처 한 장을 여러 단계에 붙이고 보이지 않는 화면을 지어낸 일이 있었다
        when(parser.parse(anyString(), anyString(), anyList())).thenReturn(new AiStepsResult("그림 테스트", List.of(
                new AiStep(1, "홈", "프로필", "top-right", List.of(), null, null, aiSpec("프로필")),
                new AiStep(2, "프로필", "멤버십 해지", "middle", List.of(), 1, null, aiSpec("멤버십 해지")),
                new AiStep(3, "계정", "해지", "middle", List.of(), 1, null, aiSpec("해지")))));
        Submission submission = pending();
        doneCapture(submission, 1);

        mvc.perform(post("/admin/submissions/{id}/ai-steps", submission.getId()).with(csrf()));

        assertEquals(List.of(
                ScreenSpec.fromStep("홈", "프로필", "top-right", List.of(), ScreenSpec.Frame.PHONE_ANDROID),
                ScreenSpec.fromStep("프로필", "멤버십 해지", "middle", List.of(), ScreenSpec.Frame.PHONE_ANDROID),
                ScreenSpec.fromStep("계정", "해지", "middle", List.of(), ScreenSpec.Frame.PHONE_ANDROID)), storedSpecs(submission));
    }

    @Test
    void longStepsWithSpecsFitInStorage() {
        // 단계 20개에 명세가 모두 붙어도 저장할 수 있어야 한다 (예전 칸은 5000자)
        List<String> menus = List.of("가".repeat(50), "나".repeat(50), "다".repeat(50), "라".repeat(50));
        List<AiStep> steps = new java.util.ArrayList<>();
        for (int order = 1; order <= 20; order++) {
            String screen = "화면" + "가".repeat(45) + order;
            String target = "버튼" + "나".repeat(45) + order;
            steps.add(new AiStep(order, screen, target, "middle", menus, null, null,
                    ScreenSpec.fromStep(screen, target, "middle", menus, ScreenSpec.Frame.PHONE_ANDROID)));
        }
        String json = aiStepsJson.write(new AiStepsResult("넷플릭스", steps));
        assertTrue(json.length() > 5000);

        Submission submission = submissions.save(new Submission("넷플릭스", "긴 단계", null, Set.of(CancelChannel.APP), null, null));
        submission.updateAiSteps(json);
        submission.recordGuideContext(GuideMode.CANCEL, PaymentRoute.WEBSITE, GuideDevice.DESKTOP, null);
        submission.approve(subscriptionRepository.findBySlug("netflix").orElseThrow());
        entityManager.flush();
        paymentGuideService.publishReport(submission, aiStepsJson.read(json).steps());
        entityManager.flush();
        entityManager.clear();

        assertEquals(json, submissions.findById(submission.getId()).orElseThrow().getAiStepsJson());
    }

    // ---------- 그림 4단계: 서비스 화면 모음을 이름으로 맞춰 쓴다 (AI에는 보내지 않는다) ----------

    private static final ScreenSpec ACCOUNT = new ScreenSpec(ScreenSpec.Frame.PHONE_ANDROID, ScreenSpec.ScreenType.SETTINGS,
            new ScreenSpec.Header("계정", true, List.of()),
            List.of(new ScreenSpec.Part(ScreenSpec.PartKind.ROW, "알림", "r1c1", false),
                    new ScreenSpec.Part(ScreenSpec.PartKind.ROW, "멤버십 해지", "r2c1", true)), null, null);

    private Submission netflixReport(GuideDevice device, String rawText) {
        serviceScreens.save(new com.whtngml.subscription_cancel_guide.domain.ServiceScreen(
                subscriptionRepository.findBySlug("netflix").orElseThrow(), ACCOUNT, java.time.LocalDate.now()));
        Submission submission = submissions.save(new Submission("넷플릭스", rawText, null, Set.of(CancelChannel.APP), null, null));
        submission.recordGuideContext(GuideMode.CANCEL, PaymentRoute.WEBSITE, device, null);
        return submission;
    }

    private void aiReturns(AiStep step) {
        when(parser.isAvailable()).thenReturn(true);
        when(parser.parse(anyString(), anyString(), anyList())).thenReturn(new AiStepsResult("넷플릭스", List.of(step)));
    }

    // "캡처로 보여 주기"는 관리자만 정한다. AI 답에 들어 있어도 버린다
    @Test
    void aiCaptureIsDropped() {
        aiReturns(new AiStep(1, "계정", "알림", "middle", List.of(), null, null)
                .withCapture(com.whtngml.subscription_cancel_guide.dto.StepCapture.ofId(5)));
        Submission submission = netflixReport(GuideDevice.ANDROID, "계정에서 알림을 눌러요.");

        submissionService.generatePicture(submission.getId());

        assertNull(submissionService.getReviewSteps(submission).getFirst().capture());
    }

    @Test
    void collectionSpecIsUsedWhenNameAndTargetMatch() {
        aiReturns(new AiStep(1, "계정", "알림", "middle", List.of(), null, null));
        Submission submission = netflixReport(GuideDevice.ANDROID, "계정에서 알림을 눌러요.");

        submissionService.generatePicture(submission.getId());

        assertEquals(List.of(ACCOUNT.retarget("알림").orElseThrow()), storedSpecs(submission));
    }

    @Test
    void ownCaptureSpecBeatsCollection() {
        aiReturns(new AiStep(1, "계정", "멤버십 해지", "middle", List.of(), 1, null, aiSpec("멤버십 해지")));
        Submission submission = netflixReport(GuideDevice.ANDROID, "계정에서 멤버십 해지를 눌러요.");
        doneCapture(submission, 1);

        submissionService.generatePicture(submission.getId());

        assertEquals(List.of(aiSpec("멤버십 해지").withFrame(ScreenSpec.Frame.PHONE_ANDROID)), storedSpecs(submission));
    }

    @Test
    void collectionNeedsSameFrame() {
        aiReturns(new AiStep(1, "계정", "알림", "middle", List.of(), null, null));
        Submission submission = netflixReport(GuideDevice.IOS, "계정에서 알림을 눌러요.");

        submissionService.generatePicture(submission.getId());

        assertEquals(List.of(ScreenSpec.fromStep("계정", "알림", "middle", List.of(), ScreenSpec.Frame.PHONE_IOS)), storedSpecs(submission));
    }

    @Test
    void collectionNeedsTargetInScreen() {
        aiReturns(new AiStep(1, "계정", "구독 취소", "middle", List.of(), null, null));
        Submission submission = netflixReport(GuideDevice.ANDROID, "계정에서 구독 취소를 눌러요.");

        submissionService.generatePicture(submission.getId());

        assertEquals(List.of(ScreenSpec.fromStep("계정", "구독 취소", "middle", List.of(), ScreenSpec.Frame.PHONE_ANDROID)),
                storedSpecs(submission));
    }

    @Test
    void collectionIsNotSentToAi() {
        aiReturns(new AiStep(1, "계정", "멤버십 해지", "middle", List.of(), null, null));
        Submission submission = netflixReport(GuideDevice.ANDROID, "계정에서 멤버십 해지를 눌러요.");

        submissionService.generatePicture(submission.getId());

        verify(parser).parse(anyString(), org.mockito.ArgumentMatchers.argThat(text -> !text.contains("알림")), anyList());
        assertEquals(List.of(ACCOUNT), storedSpecs(submission));
    }
}
