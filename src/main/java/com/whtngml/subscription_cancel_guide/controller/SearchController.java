package com.whtngml.subscription_cancel_guide.controller;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.util.UriComponentsBuilder;

// 예전 검색 주소(/search)는 서비스 찾기 검색으로 보낸다. 검색 방식은 한 곳(ServiceSearch)에서만 관리한다
@Controller
public class SearchController {

    @GetMapping("/search")
    public String search(@RequestParam(defaultValue = "") String q) {
        String keyword = q.strip();
        if (keyword.isEmpty()) {
            return "redirect:/services";
        }
        return "redirect:" + UriComponentsBuilder.fromPath("/services").queryParam("q", keyword).encode().build().toUriString();
    }
}
