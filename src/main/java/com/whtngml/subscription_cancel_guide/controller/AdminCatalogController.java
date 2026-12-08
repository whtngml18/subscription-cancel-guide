package com.whtngml.subscription_cancel_guide.controller;

import com.whtngml.subscription_cancel_guide.ai.AliasSuggestionClient;
import com.whtngml.subscription_cancel_guide.dto.CatalogMetadataForm;
import com.whtngml.subscription_cancel_guide.domain.*;
import com.whtngml.subscription_cancel_guide.service.CatalogMetadataService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.WebDataBinder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequiredArgsConstructor
@RequestMapping("/admin/guides/{id}/catalog")
public class AdminCatalogController {
    private final CatalogMetadataService metadata;
    private final AliasSuggestionClient aliasSuggester;

    @InitBinder("form")
    void limits(WebDataBinder binder) {
        binder.setAutoGrowCollectionLimit(100);
    }

    @GetMapping
    public String edit(@PathVariable Long id, @RequestParam(defaultValue = "false") boolean suggest, Model model) {
        CatalogMetadataForm form = metadata.getForm(id);
        form.getPlans().add(new CatalogMetadataForm.PlanForm());
        if (suggest && aliasSuggester.isAvailable()) addSuggestions(id, form);
        form.getAliases().add(new CatalogMetadataForm.AliasForm());
        model.addAttribute("form", form);
        return page(id, model);
    }

    @PostMapping
    public String save(@PathVariable Long id, @Valid @ModelAttribute("form") CatalogMetadataForm form,
                       BindingResult errors, Model model, RedirectAttributes redirect) {
        if (errors.hasErrors()) return page(id, model);
        metadata.save(id, form);
        redirect.addFlashAttribute("message", "요금제와 검색 정보를 저장했어요.");
        return "redirect:/admin/guides/" + id + "/catalog";
    }

    // AI 별칭 후보를 "확인 필요" 줄로 붙인다. 이미 있는 값은 빼고, 저장은 관리자가 체크한 줄만
    private void addSuggestions(Long id, CatalogMetadataForm form) {
        var subscription = metadata.getSubscription(id);
        java.util.List<String> existing = form.getAliases().stream().map(CatalogMetadataForm.AliasForm::getValue)
                .filter(value -> value != null && !value.isBlank()).toList();
        java.util.Set<String> seen = new java.util.HashSet<>();
        existing.forEach(value -> seen.add(value.strip().toLowerCase(java.util.Locale.ROOT)));
        seen.add(subscription.getName().strip().toLowerCase(java.util.Locale.ROOT));
        var suggestions = aliasSuggester.suggest(subscription.getName(), subscription.getOfficialCancelUrl(), existing);
        java.util.Map<SearchAliasType, java.util.List<String>> byType = new java.util.LinkedHashMap<>();
        byType.put(SearchAliasType.SERVICE_NAME, new java.util.ArrayList<>(suggestions.englishNames()));
        byType.get(SearchAliasType.SERVICE_NAME).addAll(suggestions.appNames());
        byType.get(SearchAliasType.SERVICE_NAME).addAll(suggestions.formerNames());
        byType.put(SearchAliasType.COMPANY, suggestions.companyNames());
        byType.forEach((type, values) -> {
            for (String value : values) {
                if (!seen.add(value.strip().toLowerCase(java.util.Locale.ROOT))) continue;
                CatalogMetadataForm.AliasForm row = new CatalogMetadataForm.AliasForm();
                row.setType(type);
                row.setValue(value);
                row.setSuggested(true);
                form.getAliases().add(row);
            }
        });
    }

    private String page(Long id, Model model) {
        model.addAttribute("aiAliasAvailable", aliasSuggester.isAvailable());
        model.addAttribute("subscription", metadata.getSubscription(id));
        model.addAttribute("periods", BillingPeriod.values());
        model.addAttribute("aliasTypes", SearchAliasType.values());
        model.addAttribute("adminMenu", "guides");
        return "admin/catalog-metadata";
    }
}

