package com.whtngml.subscription_cancel_guide.controller;

import com.whtngml.subscription_cancel_guide.domain.SearchAliasType;
import com.whtngml.subscription_cancel_guide.repository.SubscriptionRepository;
import com.whtngml.subscription_cancel_guide.service.SearchMissService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.Arrays;

// 결과가 0건이었던 검색어: 별칭으로 추가하거나, 새 서비스로 등록하거나, 지운다
@Controller
@RequiredArgsConstructor
@RequestMapping("/admin/search-misses")
public class AdminSearchMissController {

    private final SearchMissService searchMisses;
    private final SubscriptionRepository services;

    @ModelAttribute("adminMenu")
    public String adminMenu() {
        return "search-misses";
    }

    @GetMapping
    public String list(Model model) {
        model.addAttribute("misses", searchMisses.top());
        model.addAttribute("services", services.findAllByOrderByNameAsc());
        model.addAttribute("aliasTypes", Arrays.stream(SearchAliasType.values()).filter(t -> t != SearchAliasType.DOMAIN).toList());
        return "admin/search-misses";
    }

    @PostMapping("/{id}/alias")
    public String addAlias(@PathVariable Long id, @RequestParam Long subscriptionId, @RequestParam SearchAliasType type,
                           RedirectAttributes redirectAttributes) {
        searchMisses.addAsAlias(id, subscriptionId, type);
        redirectAttributes.addFlashAttribute("message", "별칭으로 추가했어요. 이제 이 검색어로 찾을 수 있어요.");
        return "redirect:/admin/search-misses";
    }

    @PostMapping("/{id}/delete")
    public String delete(@PathVariable Long id) {
        searchMisses.delete(id);
        return "redirect:/admin/search-misses";
    }
}
