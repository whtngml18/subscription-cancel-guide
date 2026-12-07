package com.whtngml.subscription_cancel_guide.config;

import com.whtngml.subscription_cancel_guide.service.UserAccountService;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.security.web.authentication.SavedRequestAwareAuthenticationSuccessHandler;
import org.springframework.security.web.savedrequest.HttpSessionRequestCache;
import org.springframework.security.web.savedrequest.SavedRequest;
import org.springframework.stereotype.Component;

import java.io.IOException;

@Component
public class OAuthLoginSuccessHandler implements AuthenticationSuccessHandler {
    private final UserAccountService accounts;
    private final HttpSessionRequestCache requestCache = new HttpSessionRequestCache();
    private final SavedRequestAwareAuthenticationSuccessHandler redirect = new SavedRequestAwareAuthenticationSuccessHandler();

    public OAuthLoginSuccessHandler(UserAccountService accounts) { this.accounts = accounts; }

    @Override
    public void onAuthenticationSuccess(HttpServletRequest request, HttpServletResponse response,
                                        Authentication authentication) throws IOException, ServletException {
        if (authentication instanceof OAuth2AuthenticationToken token) {
            UserAccountService.RegistrationResult result = accounts.register(token);
            if (result.created()) {
                SavedRequest saved = requestCache.getRequest(request, response);
                String target = saved == null ? null : safeMyTarget(request, saved.getRedirectUrl());
                if (target != null) request.getSession(true).setAttribute("postLoginTarget", target);
                response.sendRedirect(response.encodeRedirectURL(request.getContextPath() + "/my/onboarding"));
                return;
            }
        }
        redirect.onAuthenticationSuccess(request, response, authentication);
    }

    private String safeMyTarget(HttpServletRequest request, String redirectUrl) {
        try {
            java.net.URI uri = java.net.URI.create(redirectUrl);
            String context = request.getContextPath();
            String path = uri.getRawPath();
            if (!java.util.Objects.equals(uri.getHost(), request.getServerName()) || path == null
                    || !path.startsWith(context + "/my/") || path.startsWith(context + "/my/../")) return null;
            return path.substring(context.length()) + (uri.getRawQuery() == null ? "" : "?" + uri.getRawQuery());
        } catch (RuntimeException ignored) {
            return null;
        }
    }
}
