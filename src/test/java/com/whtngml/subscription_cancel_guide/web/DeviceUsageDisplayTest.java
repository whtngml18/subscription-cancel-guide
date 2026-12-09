package com.whtngml.subscription_cancel_guide.web;

import com.whtngml.subscription_cancel_guide.device.UsageSummary;
import com.whtngml.subscription_cancel_guide.domain.AppUser;
import com.whtngml.subscription_cancel_guide.domain.DailyUsage;
import com.whtngml.subscription_cancel_guide.domain.DeviceSource;
import com.whtngml.subscription_cancel_guide.domain.UserSubscription;
import com.whtngml.subscription_cancel_guide.repository.AppUserRepository;
import com.whtngml.subscription_cancel_guide.repository.DailyUsageRepository;
import com.whtngml.subscription_cancel_guide.repository.SubscriptionRepository;
import com.whtngml.subscription_cancel_guide.repository.UserSubscriptionRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 사용 기록 화면의 "기기에서 받은 사용 기록 (최근 30일)" (설계 6장)
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class DeviceUsageDisplayTest {

    @Autowired MockMvc mvc;
    @Autowired AppUserRepository users;
    @Autowired SubscriptionRepository subscriptions;
    @Autowired UserSubscriptionRepository userSubscriptions;
    @Autowired DailyUsageRepository usages;

    private DailyUsage usage(UserSubscription subscription, LocalDate date, DeviceSource source, Integer minutes, Integer launches) {
        DailyUsage usage = new DailyUsage(subscription, date, source);
        usage.overwrite(minutes, launches);
        return usage;
    }

    @Test
    void summaryCountsDaysMinutesAndSources() {
        AppUser me = DeviceTestSupport.user(users, "summary-me");
        UserSubscription netflix = DeviceTestSupport.subscribe(userSubscriptions, me, DeviceTestSupport.service(subscriptions, "netflix"));
        LocalDate today = LocalDate.now();
        UsageSummary summary = UsageSummary.of(List.of(
                usage(netflix, today, DeviceSource.ANDROID, 30, 2),
                usage(netflix, today, DeviceSource.IOS_SHORTCUT, null, 1),
                usage(netflix, today.minusDays(1), DeviceSource.ANDROID, 0, 0),
                usage(netflix, today.minusDays(2), DeviceSource.IOS_SHORTCUT, null, 3)));
        assertThat(summary.usedDays()).isEqualTo(2);
        assertThat(summary.minutes()).isEqualTo(30);
        assertThat(summary.launches()).isEqualTo(6);
        assertThat(summary.sources()).extracting(UsageSummary.SourceLine::source)
                .containsExactly(DeviceSource.ANDROID, DeviceSource.IOS_SHORTCUT);
        assertThat(UsageSummary.of(List.of(usage(netflix, today, DeviceSource.IOS_SHORTCUT, null, 1))).minutes()).isNull();
    }

    @Test
    void usagePageShowsDeviceRecords() throws Exception {
        AppUser me = DeviceTestSupport.user(users, "display-me");
        UserSubscription netflix = DeviceTestSupport.subscribe(userSubscriptions, me, DeviceTestSupport.service(subscriptions, "netflix"));
        mvc.perform(get("/my/subscriptions/{id}/usage", netflix.getId()).with(DeviceTestSupport.login(me)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("아직 연결된 기기에서 받은 기록이 없어요.")));
        usages.save(usage(netflix, LocalDate.now(), DeviceSource.ANDROID, 90, 4));
        usages.save(usage(netflix, LocalDate.now().minusDays(3), DeviceSource.ANDROID, 30, 1));
        usages.flush();
        mvc.perform(get("/my/subscriptions/{id}/usage", netflix.getId()).with(DeviceTestSupport.login(me)))
                .andExpect(content().string(containsString("기기에서 받은 사용 기록 (최근 30일)")))
                .andExpect(content().string(containsString("사용한 날 2일")))
                .andExpect(content().string(containsString("2시간")))
                .andExpect(content().string(containsString("안드로이드 앱")));
    }
}
