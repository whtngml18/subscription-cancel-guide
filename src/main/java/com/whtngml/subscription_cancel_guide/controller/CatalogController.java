package com.whtngml.subscription_cancel_guide.controller;

import com.whtngml.subscription_cancel_guide.dto.CatalogQuery;
import com.whtngml.subscription_cancel_guide.repository.CategoryRepository;
import com.whtngml.subscription_cancel_guide.service.CatalogService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

@Controller @RequiredArgsConstructor
public class CatalogController {
    private final CatalogService catalog;
    private final CategoryRepository categories;
    @GetMapping("/services")
    public String services(@RequestParam(defaultValue = "") String q,
                           @RequestParam(defaultValue = "") String category,
                           @RequestParam(defaultValue = "name") String sort, Model model) {
        fill(model, new CatalogQuery(q, category, sort));
        return "services";
    }
    @GetMapping("/services/cards")
    public String cards(@RequestParam(defaultValue = "") String q,
                        @RequestParam(defaultValue = "") String category,
                        @RequestParam(defaultValue = "name") String sort, Model model) {
        fill(model, new CatalogQuery(q, category, sort));
        return "fragments/catalog :: cards";
    }
    private void fill(Model model, CatalogQuery query) {
        var categoryList = categories.findAll();
        model.addAttribute("query", query);
        model.addAttribute("cards", catalog.search(query));
        model.addAttribute("categories", categoryList);
        String title = query.q().isEmpty()
                ? categoryList.stream().filter(category -> category.getSlug().equals(query.category()))
                    .map(category -> category.getName()).findFirst().orElse("전체 서비스")
                : "검색 결과";
        model.addAttribute("resultTitle", title);
    }
}
