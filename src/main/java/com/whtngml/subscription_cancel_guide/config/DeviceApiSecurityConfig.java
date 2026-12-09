package com.whtngml.subscription_cancel_guide.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;

/**
 * 기기 API(/api/device/**) 전용 보안 체인. 화면 체인과 따로 두어 세션을 만들지 않고 CSRF를 끈다.
 * 인증은 기기 토큰(Bearer, 아이폰 단축어는 본문 token)이며 DeviceApiController가 확인한다. 화면 체인은 그대로다.
 */
@Configuration
public class DeviceApiSecurityConfig {

    @Bean
    @Order(1)
    public SecurityFilterChain deviceApiChain(HttpSecurity http) throws Exception {
        http
                .securityMatcher("/api/device/**")
                .authorizeHttpRequests(auth -> auth.anyRequest().permitAll())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .csrf(csrf -> csrf.disable())
                .requestCache(cache -> cache.disable())
                .securityContext(context -> context.disable())
                .formLogin(form -> form.disable())
                .httpBasic(basic -> basic.disable())
                .logout(logout -> logout.disable());
        return http.build();
    }
}
