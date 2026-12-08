package com.whtngml.subscription_cancel_guide.config;

import com.whtngml.subscription_cancel_guide.domain.*;
import com.whtngml.subscription_cancel_guide.dto.UserSubscriptionForm;
import com.whtngml.subscription_cancel_guide.repository.*;
import com.whtngml.subscription_cancel_guide.service.UserAlertPreferenceService;
import com.whtngml.subscription_cancel_guide.service.UserSubscriptionService;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.EnumSet;
import java.util.Set;

/**
 * 사용 흐름 시연용 임시 데이터. local-test 프로필에서만 만들어진다(운영·기본 설정에는 없음).
 * - 앱이 켜질 때: 서비스 10개(data.sql 3개 + 시연용 7개)의 요금제·결제처별 안내, 관리자 검토용 제보·문의
 * - 로컬 테스트 계정으로 처음 로그인할 때: seedAccount()가 구독·사용 기록·알림을 만든다
 * 가격과 안내 문구는 시연용 예시라 실제와 다를 수 있다. 요금제 출처는 example.com으로 둔다.
 */
@Component
@Profile("local-test")
@RequiredArgsConstructor
public class LocalDemoData implements ApplicationRunner {

    static final String DEMO_CAUTION = "시연용 예시 안내예요. 실제 화면과 다를 수 있어요.";
    private static final String DEMO_SOURCE = "https://example.com/demo-pricing";
    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

    private final CategoryRepository categories;
    private final SubscriptionRepository services;
    private final GuideStepRepository steps;
    private final SubscriptionPlanRepository plans;
    private final PaymentGuideRepository paymentGuides;
    private final SubmissionRepository submissions;
    private final ContactInquiryRepository contacts;
    private final ServiceSearchAliasRepository searchAliases;
    private final UserSubscriptionService userSubscriptions;
    private final SubscriptionUsageRecordRepository usageRecords;
    private final NotificationDeliveryRepository deliveries;
    private final UserAlertPreferenceService alertPreferences;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (services.findBySlug("youtube-premium").isPresent()) return; // 이미 넣었으면 건너뛴다

        // 1. 서비스 찾기 → 가이드 → 계산기
        addService("ott", "유튜브 프리미엄", "youtube-premium", "#FF0000", Difficulty.EASY, Set.of(CancelChannel.APP, CancelChannel.WEB),
                "프로필", "구매 항목 및 멤버십", "멤버십 관리", "멤버십 해지");
        addService("ott", "디즈니플러스", "disney-plus", "#113CCF", Difficulty.NORMAL, Set.of(CancelChannel.WEB),
                "프로필", "계정", "구독", "구독 취소");
        addService("shopping", "쿠팡 와우", "coupang-wow", "#E52528", Difficulty.HARD, Set.of(CancelChannel.APP, CancelChannel.WEB),
                "마이쿠팡", "와우 멤버십", "멤버십 해지", "해지 신청");
        addService("shopping", "네이버플러스 멤버십", "naver-plus", "#03C75A", Difficulty.NORMAL, Set.of(CancelChannel.WEB),
                "MY", "멤버십 관리", "해지 예약", null);
        addService("ai", "ChatGPT Plus", "chatgpt-plus", "#10A37F", Difficulty.EASY, Set.of(CancelChannel.WEB),
                "프로필", "설정", "구독 관리", "구독 취소");
        addService("life", "배민클럽", "baemin-club", "#2AC1BC", Difficulty.NORMAL, Set.of(CancelChannel.APP),
                "마이배민", "배민클럽", "해지하기", null);
        addService("music", "스포티파이", "spotify", "#1DB954", Difficulty.EASY, Set.of(CancelChannel.WEB),
                "계정", "구독 관리", "요금제 변경", "프리미엄 취소");

        addPlan("netflix", "시연용 스탠다드", "13500", BillingPeriod.MONTHLY);
        addPlan("netflix", "시연용 광고형 스탠다드", "5500", BillingPeriod.MONTHLY);
        addPlan("tving", "시연용 스탠다드", "13500", BillingPeriod.MONTHLY);
        addPlan("melon", "시연용 스트리밍 클럽", "7900", BillingPeriod.MONTHLY);
        addPlan("melon", "시연용 스트리밍 클럽 연간", "79000", BillingPeriod.YEARLY);
        addPlan("youtube-premium", "시연용 개인", "14900", BillingPeriod.MONTHLY);
        addPlan("disney-plus", "시연용 스탠다드", "9900", BillingPeriod.MONTHLY);
        addPlan("coupang-wow", "시연용 와우", "7890", BillingPeriod.MONTHLY);
        addPlan("naver-plus", "시연용 월간", "4900", BillingPeriod.MONTHLY);
        addPlan("chatgpt-plus", "시연용 Plus", "29000", BillingPeriod.MONTHLY);
        addPlan("baemin-club", "시연용 월간", "3990", BillingPeriod.MONTHLY);
        addPlan("spotify", "시연용 개인", "11990", BillingPeriod.MONTHLY);

        addPaymentGuide("netflix", PaymentRoute.APPLE, GuideMode.CANCEL, GuideDevice.IOS, "아이폰에서 Apple로 결제했다면",
                "설정 앱에서 이름을 누르고 구독을 고른 뒤 넷플릭스 구독을 취소해요.");
        addPaymentGuide("netflix", PaymentRoute.GOOGLE, GuideMode.REFUND, GuideDevice.ANDROID, "Google Play로 결제했다면",
                "Google Play 주문 내역에서 결제를 고르고 환불 요청을 보내요.");
        addPaymentGuide("youtube-premium", PaymentRoute.GOOGLE, GuideMode.CANCEL, GuideDevice.ANDROID, "안드로이드 앱에서 해지",
                "YouTube 앱 프로필 > 구매 항목 및 멤버십에서 멤버십을 해지해요.");
        addPaymentGuide("coupang-wow", PaymentRoute.WEBSITE, GuideMode.REFUND, GuideDevice.DESKTOP, "PC에서 환불 요청",
                "와우 멤버십을 해지한 뒤 혜택을 쓰지 않았다면 고객센터에 환불을 요청해요.");

        // 검색 시연: 영어 이름·운영사 별칭 (오타·초성·한/영 자판 변환은 이름만으로도 동작)
        addAlias("netflix", SearchAliasType.SERVICE_NAME, "Netflix");
        addAlias("tving", SearchAliasType.SERVICE_NAME, "TVING");
        addAlias("melon", SearchAliasType.COMPANY, "카카오엔터테인먼트");
        addAlias("youtube-premium", SearchAliasType.SERVICE_NAME, "YouTube Premium");
        addAlias("disney-plus", SearchAliasType.SERVICE_NAME, "Disney+");
        addAlias("coupang-wow", SearchAliasType.COMPANY, "쿠팡");
        addAlias("naver-plus", SearchAliasType.COMPANY, "네이버");
        addAlias("chatgpt-plus", SearchAliasType.COMPANY, "OpenAI");
        addAlias("baemin-club", SearchAliasType.COMPANY, "우아한형제들");
        addAlias("spotify", SearchAliasType.SERVICE_NAME, "Spotify");

        // 2. 제보 → 관리자 검토 (대기 3개)
        submissions.save(new Submission("왓챠", "홈에서 오른쪽 위 프로필을 눌러요.\n멤버십 관리를 누르고 해지를 눌러요.",
                null, Set.of(CancelChannel.WEB), null, null));
        submissions.save(new Submission("밀리의 서재", "앱 아래쪽 MY 탭에서 구독 관리를 눌러요.\n정기결제 해지를 누르고 확인해요.",
                null, Set.of(CancelChannel.APP), "앱스토어 결제는 앱스토어에서 해지해야 해요.", null));
        submissions.save(new Submission("웨이브", "PC에서 MY를 누르고 이용권 관리로 가요.\n해지 신청을 눌러요.",
                null, Set.of(CancelChannel.WEB), null, null));

        // 3. 문의 → 관리자 처리 (상태별 1개씩 + 서비스 제보)
        addContact(ContactCategory.SITE, "목록에 원하는 서비스가 없어요", "라프텔 해지 방법도 추가해 주세요.", ContactStatus.RECEIVED);
        addContact(ContactCategory.OTHER, "[서비스 제보] 라프텔", "서비스 이름: 라프텔\n공식 사이트: https://laftel.net", ContactStatus.RECEIVED);
        addContact(ContactCategory.SITE, "티빙 안내의 메뉴 이름이 달라요", "앱에서는 이용권 대신 구독 관리로 보여요.", ContactStatus.REVIEWING);
        addContact(ContactCategory.SITE, "계산기 합계가 이상해요", "연간 요금제를 넣으면 월 금액이 맞는지 궁금해요.", ContactStatus.COMPLETED);
        addContact(ContactCategory.OTHER, "제휴 문의", "구독 관리 앱 제휴를 제안드려요.", ContactStatus.ON_HOLD);
    }

    /** 로컬 테스트 계정으로 처음 로그인할 때 부른다. 구독 4개(결제일 2·6·19·27일 뒤), 해지한 구독 1개, 사용 기록, 알림. */
    @Transactional
    public void seedAccount(AppUser owner) {
        alertPreferences.saveEmail(owner, null, false, 3);
        LocalDate today = LocalDate.now(SEOUL);
        UserSubscription netflix = subscribe(owner, "netflix", "시연용 스탠다드", today.plusDays(2), PaymentRoute.WEBSITE, 3);
        UserSubscription youtube = subscribe(owner, "youtube-premium", "시연용 개인", today.plusDays(6), PaymentRoute.GOOGLE, 22);
        subscribe(owner, "melon", "시연용 스트리밍 클럽 연간", today.plusDays(19), PaymentRoute.WEBSITE, 30);
        subscribe(owner, "chatgpt-plus", "시연용 Plus", today.plusDays(27), PaymentRoute.APPLE, 12);
        subscribe(owner, "disney-plus", "시연용 스탠다드", today.plusDays(11), PaymentRoute.WEBSITE, 0)
                .markCanceled(today.minusDays(5));

        // 지난 두 달 사용 기록 (이번 달 기록은 구독을 만들 때 들어간다)
        LocalDate thisMonth = today.withDayOfMonth(1);
        usageRecords.save(new SubscriptionUsageRecord(netflix, thisMonth.minusMonths(1), 6));
        usageRecords.save(new SubscriptionUsageRecord(netflix, thisMonth.minusMonths(2), 9));
        usageRecords.save(new SubscriptionUsageRecord(youtube, thisMonth.minusMonths(1), 25));
        usageRecords.save(new SubscriptionUsageRecord(youtube, thisMonth.minusMonths(2), 19));

        NotificationDelivery alert = new NotificationDelivery(netflix, netflix.getNextBillingDate(), NotificationChannel.IN_APP,
                "넷플릭스 결제일이 2일 남았어요. 이번 달 이용 3회라 해지도 고려해 보세요.");
        alert.markSent();
        deliveries.save(alert);
    }

    private void addService(String categorySlug, String name, String slug, String color, Difficulty difficulty,
                            Set<CancelChannel> channels, String... targets) {
        Category category = categories.findBySlug(categorySlug).orElseThrow();
        Subscription service = services.save(new Subscription(category, name, slug, color,
                "해지해도 다음 결제일 전까지 이용할 수 있어요. (시연용 예시)", LocalDate.now(SEOUL)));
        service.updateDetails(channels.isEmpty() ? EnumSet.noneOf(CancelChannel.class) : EnumSet.copyOf(channels),
                DEMO_CAUTION, difficulty, null, difficulty == Difficulty.HARD ? 10 : 3);
        // 단계: 앞 화면에서 다음 메뉴를 누른다. null이면 그 앞 단계에서 끝난다
        String screen = "홈";
        int order = 1;
        for (String target : targets) {
            if (target == null) break;
            steps.save(new GuideStep(service, order, screen, target, order == 1 ? "top-right" : "middle",
                    target + "을(를) 눌러요.", null));
            screen = target;
            order++;
        }
    }

    private void addPlan(String slug, String name, String amount, BillingPeriod period) {
        SubscriptionPlan plan = new SubscriptionPlan(services.findBySlug(slug).orElseThrow());
        BigDecimal value = new BigDecimal(amount);
        BigDecimal monthly = period == BillingPeriod.YEARLY ? value.divide(BigDecimal.valueOf(12), 0, RoundingMode.HALF_UP) : value;
        plan.update(name, value, "KRW", period, monthly, DEMO_SOURCE, LocalDate.now(SEOUL), "시연용 예시 요금", true);
        plans.save(plan);
    }

    private void addPaymentGuide(String slug, PaymentRoute route, GuideMode mode, GuideDevice device, String title, String instructions) {
        PaymentGuide guide = new PaymentGuide(services.findBySlug(slug).orElseThrow());
        guide.update(route, mode, device, title, instructions, DEMO_CAUTION, null, LocalDate.now(SEOUL));
        paymentGuides.save(guide);
    }

    private void addAlias(String slug, SearchAliasType type, String value) {
        ServiceSearchAlias alias = new ServiceSearchAlias(services.findBySlug(slug).orElseThrow());
        alias.update(type, value);
        searchAliases.save(alias);
    }

    private void addContact(ContactCategory category, String subject, String message, ContactStatus status) {
        ContactInquiry inquiry = new ContactInquiry(null, category, "demo@example.invalid", subject, message);
        inquiry.changeStatus(status);
        contacts.save(inquiry);
    }

    private UserSubscription subscribe(AppUser owner, String slug, String planName, LocalDate nextBilling,
                                       PaymentRoute route, int monthlyUsage) {
        SubscriptionPlan plan = plans.findAllByActiveTrue().stream()
                .filter(p -> p.getSubscription().getSlug().equals(slug) && p.getName().equals(planName))
                .findFirst().orElseThrow();
        UserSubscriptionForm form = new UserSubscriptionForm();
        form.setPlanId(plan.getId());
        form.setBillingAmountKrw(plan.getAmount());
        form.setBillingPeriod(plan.getPeriod());
        form.setNextBillingDate(nextBilling);
        form.setPaymentRoute(route);
        form.setMonthlyUsageCount(monthlyUsage);
        form.setInAppAlertEnabled(true);
        form.setEmailAlertEnabled(false);
        return userSubscriptions.create(owner, form);
    }
}
