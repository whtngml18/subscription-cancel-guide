package com.whtngml.subscription_cancel_guide.controller;

import com.whtngml.subscription_cancel_guide.dto.CatalogQuery;
import com.whtngml.subscription_cancel_guide.repository.CategoryRepository;
import com.whtngml.subscription_cancel_guide.service.CatalogService;
import com.whtngml.subscription_cancel_guide.service.SearchMissService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

@Controller @RequiredArgsConstructor
public class CatalogController {
    private final CatalogService catalog;
    private final CategoryRepository categories;
    private final SearchMissService searchMisses;
    @GetMapping("/services")
    public String services(@RequestParam(defaultValue = "") String q,
                           @RequestParam(defaultValue = "") String category,
                           @RequestParam(required = false) String sort, Model model) {
        fill(model, new CatalogQuery(q, category, sort), true);
        return "services";
    }
    @GetMapping("/services/cards")
    public String cards(@RequestParam(defaultValue = "") String q,
                        @RequestParam(defaultValue = "") String category,
                        @RequestParam(required = false) String sort,
                        @RequestParam(defaultValue = "false") boolean record, Model model) {
        // 글자를 칠 때마다 부르는 결과 조각은 기록하지 않고, 검색을 확정(Enter)했을 때만 record=1로 기록한다
        fill(model, new CatalogQuery(q, category, sort), record);
        return "fragments/catalog :: cards";
    }
    private void fill(Model model, CatalogQuery query, boolean recordMiss) {
        var categoryList = categories.findAll();
        var cards = catalog.search(query);
        if (recordMiss && !query.q().isEmpty() && cards.isEmpty()) searchMisses.record(query.q());
        model.addAttribute("query", query);
        model.addAttribute("cards", cards);
        model.addAttribute("categories", categoryList);
        String title = query.q().isEmpty()
                ? categoryList.stream().filter(category -> category.getSlug().equals(query.category()))
                    .map(category -> category.getName()).findFirst().orElse("전체 서비스")
                : "검색 결과";
        model.addAttribute("resultTitle", title);
    }
}
