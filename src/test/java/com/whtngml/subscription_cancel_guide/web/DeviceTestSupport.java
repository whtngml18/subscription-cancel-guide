package com.whtngml.subscription_cancel_guide.web;

import com.whtngml.subscription_cancel_guide.domain.AppUser;
import com.whtngml.subscription_cancel_guide.domain.BillingPeriod;
import com.whtngml.subscription_cancel_guide.domain.IdentifierKind;
import com.whtngml.subscription_cancel_guide.domain.PaymentRoute;
import com.whtngml.subscription_cancel_guide.domain.ServiceIdentifier;
import com.whtngml.subscription_cancel_guide.domain.Subscription;
import com.whtngml.subscription_cancel_guide.domain.UserSubscription;
import com.whtngml.subscription_cancel_guide.repository.AppUserRepository;
import com.whtngml.subscription_cancel_guide.repository.ServiceIdentifierRepository;
import com.whtngml.subscription_cancel_guide.repository.SubscriptionRepository;
import com.whtngml.subscription_cancel_guide.repository.UserSubscriptionRepository;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.concurrent.atomic.AtomicInteger;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oauth2Login;

// 기기 연결·사용량 테스트가 함께 쓰는 준비물
final class DeviceTestSupport {
    private static final AtomicInteger IP = new AtomicInteger(1);

    private DeviceTestSupport() {
    }

    static AppUser user(AppUserRepository users, String providerUserId) {
        return users.save(new AppUser("test", providerUserId, providerUserId + "@example.invalid", providerUserId));
    }

    /** 이 사용자로 로그인한 요청 (oauth2Login의 등록 id는 "test", 이름은 sub 값) */
    static RequestPostProcessor login(AppUser user) {
        return oauth2Login().attributes(attributes -> attributes.put("sub", user.getProviderUserId()));
    }

    /** 연결 횟수 제한이 테스트끼리 섞이지 않게 요청마다 다른 IP */
    static RequestPostProcessor freshIp() {
        String ip = "10.9." + (IP.get() / 250) + "." + (IP.getAndIncrement() % 250 + 1);
        return request -> {
            request.setRemoteAddr(ip);
            return request;
        };
    }

    static UserSubscription subscribe(UserSubscriptionRepository repository, AppUser owner, Subscription service) {
        return repository.save(new UserSubscription(owner, service, null, service.getName(), "스탠다드",
                new BigDecimal("13500"), new BigDecimal("13500"), BillingPeriod.MONTHLY,
                LocalDate.now().plusDays(10), PaymentRoute.WEBSITE, null, false, false));
    }

    static Subscription service(SubscriptionRepository subscriptions, String slug) {
        return subscriptions.findBySlug(slug).orElseThrow();
    }

    static void identifier(ServiceIdentifierRepository identifiers, Subscription service, IdentifierKind kind, String value) {
        identifiers.save(new ServiceIdentifier(service, kind, value));
    }
}
