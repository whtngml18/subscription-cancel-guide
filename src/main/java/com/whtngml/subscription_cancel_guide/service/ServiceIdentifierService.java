package com.whtngml.subscription_cancel_guide.service;

import com.whtngml.subscription_cancel_guide.domain.IdentifierKind;
import com.whtngml.subscription_cancel_guide.domain.ServiceIdentifier;
import com.whtngml.subscription_cancel_guide.domain.Subscription;
import com.whtngml.subscription_cancel_guide.repository.ServiceIdentifierRepository;
import com.whtngml.subscription_cancel_guide.repository.SubscriptionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

/**
 * 서비스 ↔ 기기 식별자(앱 패키지, 사이트 주소 등). 관리자가 입력한다 (설계 2026-12-09-device-usage-server-design.md).
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ServiceIdentifierService {
    static final int MAX_LENGTH = 200;

    private final ServiceIdentifierRepository identifiers;
    private final SubscriptionRepository subscriptions;

    public Subscription subscription(Long subscriptionId) {
        return subscriptions.findById(subscriptionId).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    public List<ServiceIdentifier> list(Long subscriptionId) {
        subscription(subscriptionId);
        return identifiers.findAllBySubscription_IdOrderByKindAscValueAsc(subscriptionId);
    }

    /** 실패하면 IllegalArgumentException(화면에 보여 줄 문구) */
    @Transactional
    public void add(Long subscriptionId, IdentifierKind kind, String rawValue) {
        Subscription subscription = subscription(subscriptionId);
        String value = IdentifierKind.normalize(kind, rawValue);
        if (kind == null || value.isEmpty() || value.length() > MAX_LENGTH) {
            throw new IllegalArgumentException("값을 입력해 주세요.");
        }
        identifiers.findByKindAndValue(kind, value).ifPresent(existing -> {
            throw new IllegalArgumentException(existing.getSubscription().getId().equals(subscriptionId)
                    ? "이미 등록된 값이에요." : "이미 다른 서비스에 등록된 값이에요.");
        });
        identifiers.save(new ServiceIdentifier(subscription, kind, value));
    }

    @Transactional
    public void delete(Long subscriptionId, Long identifierId) {
        ServiceIdentifier identifier = identifiers.findById(identifierId)
                .filter(found -> found.getSubscription().getId().equals(subscriptionId))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        identifiers.delete(identifier);
    }
}
