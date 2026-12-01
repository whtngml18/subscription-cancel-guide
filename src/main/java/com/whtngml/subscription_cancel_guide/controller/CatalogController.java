package com.whtngml.subscription_cancel_guide.controller;

import com.whtngml.subscription_cancel_guide.dto.CatalogCard;
import com.whtngml.subscription_cancel_guide.dto.CatalogCategory;
import com.whtngml.subscription_cancel_guide.dto.CatalogQuery;
import com.whtngml.subscription_cancel_guide.service.CatalogService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.List;

// 서비스 찾기: 전체 화면(/services)과 검색할 때 카드 부분만 바꾸는 조각(/services/cards)이
// 같은 검색·정렬 결과를 쓰도록 model을 한곳(fill)에서 채운다
@Controller
@RequiredArgsConstructor
public class CatalogController {

    private final CatalogService catalogService;

    @GetMapping("/services")
    public String services(@RequestParam(required = false) String q,
                           @RequestParam(required = false) String category,
                           @RequestParam(required = false) String sort,
                           Model model) {
        fill(q, category, sort, model);
        return "services";
    }

    @GetMapping("/services/cards")
    public String cards(@RequestParam(required = false) String q,
                        @RequestParam(required = false) String category,
                        @RequestParam(required = false) String sort,
                        Model model) {
        fill(q, category, sort, model);
        return "fragments/catalog :: results";
    }

    private void fill(String q, String category, String sort, Model model) {
        List<CatalogCategory> categories = catalogService.categories();
        // 없는 카테고리 주소는 전체 목록으로 보여준다
        boolean known = categories.stream().anyMatch(c -> c.slug().equals(category));
        CatalogQuery query = new CatalogQuery(q, known ? category : null, sort);
        List<CatalogCard> cards = catalogService.search(query);

        String title = !query.q().isEmpty() ? "전체 서비스 검색 결과"
                : categories.stream().filter(c -> c.slug().equals(query.category()))
                        .map(CatalogCategory::name).findFirst().orElse("전체 서비스");
        model.addAttribute("query", query);
        model.addAttribute("categories", categories);
        model.addAttribute("total", categories.stream().mapToLong(CatalogCategory::count).sum());
        model.addAttribute("cards", cards);
        model.addAttribute("resultTitle", title);
    }
}
