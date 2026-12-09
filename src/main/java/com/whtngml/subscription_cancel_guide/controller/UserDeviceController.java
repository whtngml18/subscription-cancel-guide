package com.whtngml.subscription_cancel_guide.controller;

import com.whtngml.subscription_cancel_guide.device.DeviceLinkService;
import com.whtngml.subscription_cancel_guide.domain.AppUser;
import com.whtngml.subscription_cancel_guide.service.UserAccountService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.format.DateTimeFormatter;

// 내 정보 > 연결된 기기: 연결 코드 받기, 기기 목록, 연결 해제
@Controller
@RequiredArgsConstructor
public class UserDeviceController {
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");

    private final DeviceLinkService links;
    private final UserAccountService accounts;

    @GetMapping("/my/devices")
    public String devices(Authentication authentication, Model model) {
        AppUser owner = account(authentication);
        model.addAttribute("account", owner);
        model.addAttribute("devices", links.devices(owner));
        return "my-devices";
    }

    @PostMapping("/my/devices/link-code")
    public String linkCode(Authentication authentication, @RequestParam(defaultValue = "false") boolean agree,
                           RedirectAttributes redirectAttributes) {
        AppUser owner = account(authentication);
        if (!agree) {
            redirectAttributes.addFlashAttribute("error", "수집 항목에 동의해 주세요.");
            return "redirect:/my/devices";
        }
        var issued = links.issueCode(owner);
        redirectAttributes.addFlashAttribute("linkCode", issued.code());
        redirectAttributes.addFlashAttribute("linkCodeExpires", issued.expiresAt().format(TIME));
        return "redirect:/my/devices";
    }

    @PostMapping("/my/devices/{id}/revoke")
    public String revoke(Authentication authentication, @PathVariable Long id,
                         @RequestParam(defaultValue = "false") boolean deleteUsage, RedirectAttributes redirectAttributes) {
        links.revoke(account(authentication), id, deleteUsage);
        redirectAttributes.addFlashAttribute("message", "기기 연결을 해제했어요.");
        return "redirect:/my/devices";
    }

    private AppUser account(Authentication authentication) {
        if (!(authentication instanceof OAuth2AuthenticationToken token)) {
            throw new AccessDeniedException("내 구독은 Google 또는 카카오 로그인으로 이용할 수 있습니다.");
        }
        return accounts.requireAccount(token);
    }
}
