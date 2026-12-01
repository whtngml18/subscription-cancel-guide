package com.whtngml.subscription_cancel_guide.controller;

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

    @InitBinder("form")
    void limits(WebDataBinder binder) {
        binder.setAutoGrowCollectionLimit(100);
    }

    @GetMapping
    public String edit(@PathVariable Long id, Model model) {
        CatalogMetadataForm form = metadata.getForm(id);
        form.getPlans().add(new CatalogMetadataForm.PlanForm());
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

    private String page(Long id, Model model) {
        model.addAttribute("subscription", metadata.getSubscription(id));
        model.addAttribute("periods", BillingPeriod.values());
        model.addAttribute("aliasTypes", SearchAliasType.values());
        model.addAttribute("adminMenu", "guides");
        return "admin/catalog-metadata";
    }
}

