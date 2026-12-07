package com.whtngml.subscription_cancel_guide.service;

import com.whtngml.subscription_cancel_guide.domain.AppUser;
import com.whtngml.subscription_cancel_guide.repository.AppUserRepository;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;

@Service
public class UserAccountService {
    private final AppUserRepository users;

    public UserAccountService(AppUserRepository users) { this.users = users; }

    @Transactional
    public RegistrationResult register(OAuth2AuthenticationToken authentication) {
        String provider = authentication.getAuthorizedClientRegistrationId();
        String providerUserId = authentication.getName();
        Map<String, Object> attributes = authentication.getPrincipal().getAttributes();
        String email = text(attributes.get("email"));
        String displayName = text(attributes.get("name"));
        if ("kakao".equals(provider)) {
            Map<?, ?> account = map(attributes.get("kakao_account"));
            Map<?, ?> profile = map(account.get("profile"));
            if (email == null) email = text(account.get("email"));
            if (displayName == null) displayName = text(profile.get("nickname"));
        }
        if (displayName == null) displayName = provider;
        AppUser existing = users.findByProviderAndProviderUserId(provider, providerUserId).orElse(null);
        if (existing != null) {
            existing.refreshProfile(email, displayName);
            return new RegistrationResult(existing, false);
        }
        AppUser created = users.save(new AppUser(provider, providerUserId, email, displayName));
        return new RegistrationResult(created, true);
    }

    @Transactional(readOnly = true)
    public AppUser requireAccount(OAuth2AuthenticationToken authentication) {
        return users.findByProviderAndProviderUserId(
                authentication.getAuthorizedClientRegistrationId(), authentication.getName())
                .orElseThrow(() -> new AccessDeniedException("로그인 계정을 확인할 수 없습니다. 다시 로그인해 주세요."));
    }

    private static String text(Object value) {
        if (value == null) return null;
        String text = String.valueOf(value).trim();
        return text.isEmpty() ? null : text;
    }

    private static Map<?, ?> map(Object value) {
        return value instanceof Map<?, ?> result ? result : Map.of();
    }

    public record RegistrationResult(AppUser account, boolean created) { }
}
