package com.whtngml.subscription_cancel_guide.web;

import com.whtngml.subscription_cancel_guide.domain.CancelChannel;
import com.whtngml.subscription_cancel_guide.domain.Category;
import com.whtngml.subscription_cancel_guide.domain.IconImage;
import com.whtngml.subscription_cancel_guide.domain.Submission;
import com.whtngml.subscription_cancel_guide.domain.Subscription;
import com.whtngml.subscription_cancel_guide.repository.CategoryRepository;
import com.whtngml.subscription_cancel_guide.repository.IconImageRepository;
import com.whtngml.subscription_cancel_guide.repository.SubmissionRepository;
import com.whtngml.subscription_cancel_guide.repository.SubscriptionRepository;
import com.whtngml.subscription_cancel_guide.service.IconValidatorTest;
import org.springframework.mock.web.MockMultipartFile;

import java.util.EnumSet;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 사용자 화면이 새 디자인으로 그려지는지 확인한다 (예시 데이터 data.sql: 넷플릭스 3단계, 티빙 0단계, 멜론 3단계)
@SpringBootTest
@AutoConfigureMockMvc
@Transactional   // 테스트에서 저장한 서비스·피드백은 끝나면 되돌린다
class PublicPagesTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    CategoryRepository categoryRepository;

    @Autowired
    SubscriptionRepository subscriptionRepository;

    @Autowired
    SubmissionRepository submissionRepository;

    @Autowired
    IconImageRepository iconImageRepository;

    @Autowired
    com.whtngml.subscription_cancel_guide.repository.GuideStepRepository guideStepRepository;

    @Test
    void userPagesUseSiteCss() throws Exception {
        mvc.perform(get("/")).andExpect(status().isOk())
                .andExpect(content().string(containsString("/css/site.css")))
                .andExpect(content().string(containsString("pretendard")))
                .andExpect(content().string(not(containsString("bootstrap"))));
    }

    @Test
    void publicHomeAndLoginDoNotPromoteTheFakeDataFeatureDemo() throws Exception {
        mvc.perform(get("/"))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("href=\"/demo\""))));
        mvc.perform(get("/login"))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("href=\"/demo\""))));
        mvc.perform(get("/demo")).andExpect(status().isNotFound());
    }

    @Test
    void faqExplainsAiPlanAdviceLimitations() throws Exception {
        mvc.perform(get("/faq"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("월 이용 횟수만으로 실제 사용한 기능은 알 수 없어요.")))
                .andExpect(content().string(containsString("AI 결과는 참고 의견")));
    }

    @Test
    void serviceCatalogShowsServiceNameDifficultyAndPriceState() throws Exception {
        mvc.perform(get("/services")).andExpect(status().isOk())
                .andExpect(content().string(containsString("넷플릭스")))
                .andExpect(content().string(containsString("멜론")))
                .andExpect(content().string(containsString("catalog-grid")))
                .andExpect(content().string(containsString("해지 쉬움")))
                .andExpect(content().string(containsString("가격 확인 필요")));
    }

    @Test
    void landingLinksToServiceCatalog() throws Exception {
        mvc.perform(get("/"))
                .andExpect(content().string(containsString("href=\"/services\"")))
                .andExpect(content().string(containsString("서비스·결제처로 찾기")));
    }

    @Test
    void categoryPageHasBreadcrumbAndRows() throws Exception {
        mvc.perform(get("/category/ott")).andExpect(status().isOk())
                .andExpect(content().string(containsString("aria-label=\"위치\"")))
                .andExpect(content().string(containsString("href=\"/guide/netflix\"")))
                .andExpect(content().string(containsString("svc-icon")));
    }

    @Test
    void searchEscapesKeyword() throws Exception {
        // 예전 /search 는 서비스 찾기로 보내고, 서비스 찾기는 검색어를 그대로 출력하지 않는다
        mvc.perform(get("/search").param("q", "<script>x</script>")).andExpect(status().is3xxRedirection());
        mvc.perform(get("/services").param("q", "<script>x</script>")).andExpect(status().isOk())
                .andExpect(content().string(not(containsString("<script>x</script>"))))
                .andExpect(content().string(containsString("검색 결과가 없어요")));
    }

    @Test
    void iconWithoutBrandColor() throws Exception {
        Category ott = categoryRepository.findBySlug("ott").orElseThrow();
        subscriptionRepository.save(new Subscription(ott, "왓챠", "watcha", null, null, null));
        mvc.perform(get("/category/ott")).andExpect(status().isOk())
                .andExpect(content().string(containsString("href=\"/guide/watcha\"")))
                .andExpect(content().string(containsString("svc-icon")))
                .andExpect(content().string(not(containsString("--brand: null"))))
                .andExpect(content().string(not(containsString("--brand: ;"))));
    }

    @Test
    void guideShowsSummaryFirstAndStepsOnce() throws Exception {
        mvc.perform(get("/guide/netflix")).andExpect(status().isOk())
                .andExpect(content().string(containsString("guide-product-strip")))
                .andExpect(content().string(containsString("guide-merchant-strip")))
                .andExpect(content().string(containsString("guide-tabs")))
                .andExpect(content().string(containsString("결제 경로")))
                .andExpect(content().string(containsString("class=\"steps\"")))
                .andExpect(content().string(not(containsString("phone-list"))))
                .andExpect(content().string(containsString("환불 전후 확인")))
                .andExpect(content().string(containsString("application/ld+json")));   // SEO 유지
    }

    @Test
    void refundInfoHidesMissingNotice() throws Exception {
        String html = mvc.perform(get("/guide/melon")).andReturn().getResponse().getContentAsString();
        assertTrue(html.contains("해지 방법"));
        assertTrue(html.contains("환불 방법"));
        assertTrue(html.contains("환불할 때 주의할 점"));
        assertTrue(html.contains("환불 후 달라지는 점"));
    }

    @Test
    void guideShowsNewDetails() throws Exception {
        mvc.perform(get("/guide/netflix")).andExpect(status().isOk())
                .andExpect(content().string(containsString("공식 웹사이트")))
                .andExpect(content().string(containsString("링크 복사")))
                .andExpect(content().string(containsString("공식 안내")))
                .andExpect(content().string(containsString("rel=\"noopener noreferrer\"")))
                .andExpect(content().string(containsString("앱 마켓에서 결제했다면")));
    }

    @Test
    void guideWithoutDetailsShowsMissing() throws Exception {
        mvc.perform(get("/guide/melon")).andExpect(status().isOk())
                .andExpect(content().string(containsString("공식 요금제와 가격을 아직 확인하지 못했어요")))
                .andExpect(content().string(containsString("이 결제 경로의 해지 안내를 준비하고 있어요")))
                .andExpect(content().string(containsString("이 결제 경로의 환불 안내를 준비하고 있어요")));
    }

    @Test
    void homeRowShowsDetails() throws Exception {
        mvc.perform(get("/services"))
                .andExpect(content().string(containsString("해지 쉬움")))
                .andExpect(content().string(containsString("해지 보통")))
                .andExpect(content().string(containsString("가격 확인 필요")));
    }

    @Test
    void uploadedIconShownOnHome() throws Exception {
        IconImage icon = iconImageRepository.save(new IconImage(IconValidatorTest.PNG, "image/png"));
        subscriptionRepository.findBySlug("netflix").orElseThrow().changeIcon(icon);
        subscriptionRepository.flush();
        mvc.perform(get("/services"))
                .andExpect(content().string(containsString("src=\"/icons/" + icon.getId() + "\"")))
                .andExpect(content().string(containsString("catalog-card-icon")));
    }

    @Test
    void guideWithoutSteps() throws Exception {
        mvc.perform(get("/guide/tving")).andExpect(status().isOk())
                .andExpect(content().string(containsString("이 결제 경로의 해지 안내를 준비하고 있어요")))
                // 자체 단계가 없으면 웹사이트 해지 단계는 없다 (Google Play 칸에는 결제처 공통 단계가 보인다)
                .andExpect(content().string(not(containsString("웹사이트 해지 단계"))))
                .andExpect(content().string(containsString("모든 서비스 공통")))
                .andExpect(content().string(not(containsString("application/ld+json"))));
    }

    @Test
    void guideSplitsCancelAndRefundTabsAndKeepsLegacySteps() throws Exception {
        guideStepRepository.save(new com.whtngml.subscription_cancel_guide.domain.GuideStep(
                subscriptionRepository.findBySlug("netflix").orElseThrow(), 1, "계정", "멤버십", "", "기존 안내 단계", ""));
        mvc.perform(get("/guide/netflix")).andExpect(status().isOk())
                .andExpect(content().string(containsString("해지 방법")))
                .andExpect(content().string(containsString("환불 방법")))
                .andExpect(content().string(containsString("기존 안내 단계")))
                .andExpect(content().string(containsString("해지 전 확인")))
                .andExpect(content().string(containsString("해지 후 달라지는 점")))
                .andExpect(content().string(containsString("방법 제보하기")));
    }

    @Test
    void submitErrorsAreLinkedToFields() throws Exception {
        mvc.perform(post("/submit").param("serviceName", "").param("rawText", "짧음").with(csrf()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("aria-describedby=\"serviceName-error\"")))
                .andExpect(content().string(containsString("id=\"serviceName-error\"")))
                .andExpect(content().string(containsString("aria-invalid=\"true\"")));
    }

    @Test
    void submitSavesDetails() throws Exception {
        mvc.perform(multipart("/submit")
                        .file(new MockMultipartFile("iconFile", "w.png", "image/png", IconValidatorTest.PNG))
                        .param("serviceName", "왓챠")
                        .param("rawText", "설정에서 멤버십 해지를 눌러요.")
                        .param("channels", "APP", "WEB")
                        .param("caution", "스토어 결제는 스토어에서")
                        .with(csrf()))
                .andExpect(status().is3xxRedirection());

        Submission saved = submissionRepository.findAll().stream()
                .filter(s -> s.getServiceName().equals("왓챠")).findFirst().orElseThrow();
        assertEquals(EnumSet.of(CancelChannel.APP, CancelChannel.WEB), saved.getChannels());
        assertEquals("스토어 결제는 스토어에서", saved.getCaution());
        assertNotNull(saved.getIcon());
    }

    @Test
    void submitRejectsSvgIcon() throws Exception {
        long before = submissionRepository.count();
        mvc.perform(multipart("/submit")
                        .file(new MockMultipartFile("iconFile", "w.png", "image/png", IconValidatorTest.SVG))
                        .param("serviceName", "왓챠")
                        .param("rawText", "설정에서 멤버십 해지를 눌러요.")
                        .with(csrf()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("PNG, JPEG, WebP 이미지만")))
                .andExpect(content().string(containsString("aria-describedby=\"iconFile-error iconFile-help\"")));
        assertEquals(before, submissionRepository.count());
    }

    @Test
    void submitPageHasMoreSection() throws Exception {
        mvc.perform(get("/submit"))
                .andExpect(content().string(containsString("더 알려 주실 수 있나요?")))
                .andExpect(content().string(containsString("enctype=\"multipart/form-data\"")));
    }

    @Test
    void submitDoneOffersNextActions() throws Exception {
        mvc.perform(get("/submit/done"))
                .andExpect(content().string(containsString("다른 방법 제보")));
    }

    @Test
    void guideAllowsHelpfulFeedback() throws Exception {
        mvc.perform(get("/guide/netflix"))
                .andExpect(content().string(containsString("도움이 됐어요")))
                .andExpect(content().string(containsString("도움이 되지 않았어요")))
                .andExpect(content().string(containsString("응답은 안내를 개선하는 데 사용돼요.")));
        mvc.perform(post("/guide/netflix/feedback").param("helpful", "true").with(csrf()))
                .andExpect(status().is3xxRedirection());
    }

    @Test
    void stepPictureShowsMenusAndTarget() throws Exception {
        guideStepRepository.save(new com.whtngml.subscription_cancel_guide.domain.GuideStep(
                subscriptionRepository.findBySlug("netflix").orElseThrow(),
                9, "설정", "멤버십 해지", "bottom", null, "프로필"));

        mvc.perform(get("/guide/netflix")).andExpect(status().isOk())
                .andExpect(content().string(containsString("row-target")))
                .andExpect(content().string(containsString("프로필")))
                .andExpect(content().string(containsString("설정 화면에서 멤버십 해지을(를) 누르세요")));
    }

    @Test
    void publicPagesShareOneHeader() throws Exception {
        // 예전 상단 메뉴(site-header)를 쓰던 화면까지 모두 공통 메뉴를 쓴다
        for (String path : new String[]{"/", "/services", "/services?q=넷플릭스", "/guide/netflix", "/calculator", "/submit", "/faq", "/login"}) {
            mvc.perform(get(path)).andExpect(status().isOk())
                    .andExpect(content().string(containsString("catalog-header app-header")))
                    .andExpect(content().string(containsString(">로그인</a>")))
                    .andExpect(content().string(org.hamcrest.Matchers.not(containsString("class=\"site-header"))));
        }
    }

    @Test
    void emptyCategoryHidden() throws Exception {
        mvc.perform(get("/services"))
                .andExpect(content().string(containsString("기타")))
                .andExpect(content().string(containsString("category=etc")));
        mvc.perform(get("/services").param("category", "etc"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("0개</span>")));
    }

    @Test
    void categoryAppearsWithService() throws Exception {
        Category etc = categoryRepository.findBySlug("etc").orElseThrow();
        subscriptionRepository.save(new Subscription(etc, "Test", "test-svc", null, null, null));

        mvc.perform(get("/services").param("category", "etc"))
                .andExpect(content().string(containsString("category=etc")));
        mvc.perform(get("/services").param("category", "etc"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Test")));
    }

    @Test
    void submitShowsWriteGuide() throws Exception {
        mvc.perform(get("/submit"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("단계 작성 예시 보기")))
                .andExpect(content().string(containsString("설정에서 해지하면 돼요.")))
                .andExpect(content().string(containsString("id=\"fillTemplate\"")))
                .andExpect(content().string(containsString("/js/submit-guide.js")));
    }

    @Test
    void rejectsTemplateLeft() throws Exception {
        long before = submissionRepository.count();
        mvc.perform(post("/submit").param("serviceName", "왓챠")
                        .param("rawText", "앱 / 웹:\n1. (어디쯤) '(버튼 이름)'을 눌러요.").with(csrf()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("괄호 안을 실제 내용으로 바꿔 주세요.")));
        assertEquals(before, submissionRepository.count());
    }

    @Test
    void allowsNormalParentheses() throws Exception {
        mvc.perform(post("/submit").param("serviceName", "왓챠")
                        .param("rawText", "앱(아이폰)에서 오른쪽 위 프로필을 눌러요.").with(csrf()))
                .andExpect(status().is3xxRedirection());
    }
}
