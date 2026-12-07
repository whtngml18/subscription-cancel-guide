package com.whtngml.subscription_cancel_guide.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Configuration
public class OAuthClientConfiguration {
    @Bean
    ClientRegistrationRepository clientRegistrationRepository(Environment environment) {
        List<ClientRegistration> registrations = new ArrayList<>();
        String googleId = environment.getProperty("GOOGLE_CLIENT_ID", "").trim();
        String googleSecret = environment.getProperty("GOOGLE_CLIENT_SECRET", "").trim();
        if (!googleId.isEmpty() && !googleSecret.isEmpty()) registrations.add(google(googleId, googleSecret));

        String kakaoId = environment.getProperty("KAKAO_CLIENT_ID", "").trim();
        String kakaoSecret = environment.getProperty("KAKAO_CLIENT_SECRET", "").trim();
        if (!kakaoId.isEmpty() && !kakaoSecret.isEmpty()) registrations.add(kakao(kakaoId, kakaoSecret));

        Map<String, ClientRegistration> byId = registrations.stream()
                .collect(java.util.stream.Collectors.toUnmodifiableMap(ClientRegistration::getRegistrationId, r -> r));
        return byId::get;
    }

    private ClientRegistration google(String id, String secret) {
        return ClientRegistration.withRegistrationId("google")
                .clientId(id).clientSecret(secret).clientName("Google")
                .clientAuthenticationMethod(ClientAuthenticationMethod.CLIENT_SECRET_BASIC)
                .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                .redirectUri("{baseUrl}/login/oauth2/code/{registrationId}")
                .scope("openid", "profile", "email")
                .authorizationUri("https://accounts.google.com/o/oauth2/v2/auth")
                .tokenUri("https://oauth2.googleapis.com/token")
                .userInfoUri("https://openidconnect.googleapis.com/v1/userinfo")
                .userNameAttributeName("sub")
                .jwkSetUri("https://www.googleapis.com/oauth2/v3/certs")
                .issuerUri("https://accounts.google.com")
                .build();
    }

    private ClientRegistration kakao(String id, String secret) {
        return ClientRegistration.withRegistrationId("kakao")
                .clientId(id).clientSecret(secret).clientName("카카오")
                .clientAuthenticationMethod(ClientAuthenticationMethod.CLIENT_SECRET_POST)
                .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                .redirectUri("{baseUrl}/login/oauth2/code/{registrationId}")
                .scope("profile_nickname", "account_email")
                .authorizationUri("https://kauth.kakao.com/oauth/authorize")
                .tokenUri("https://kauth.kakao.com/oauth/token")
                .userInfoUri("https://kapi.kakao.com/v2/user/me")
                .userNameAttributeName("id")
                .build();
    }
}
