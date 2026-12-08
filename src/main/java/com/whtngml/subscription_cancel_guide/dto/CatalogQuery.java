package com.whtngml.subscription_cancel_guide.dto;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

public record CatalogQuery(String q, String category, String sort) {
    public CatalogQuery {
        q = q == null ? "" : q.strip();
        if (q.length() > 250) q = q.substring(0, 250);
        category = category == null ? "" : category.strip();
        // 검색어가 있으면 기본은 관련도순(relevance), 없으면 가나다순
        String defaultSort = q.isEmpty() ? "name" : "relevance";
        sort = sort != null && Set.of("name", "easy", "hard", "price-asc", "price-desc", "relevance").contains(sort) ? sort : defaultSort;
        if ("relevance".equals(sort) && q.isEmpty()) sort = "name";
        // 검색은 선택했던 카테고리와 관계없이 모든 서비스에서 찾는다.
        if (!q.isEmpty()) category = "";
    }

    // 정렬 버튼 주소: 지금 검색어·카테고리는 그대로 두고 정렬만 바꾼다
    public String sortLink(String newSort) {
        return link(q, category, newSort);
    }

    // 카테고리 주소: 검색어는 지우고 지금 정렬은 유지한다
    public String categoryLink(String slug) {
        return link("", slug, sort);
    }

    // 값이 비었거나 기본 정렬(검색어 없으면 name, 있으면 relevance)이면 주소에 넣지 않는다
    private static String link(String q, String category, String sort) {
        List<String> parts = new ArrayList<>();
        if (!q.isEmpty()) parts.add("q=" + URLEncoder.encode(q, StandardCharsets.UTF_8));
        if (category != null && !category.isEmpty()) parts.add("category=" + URLEncoder.encode(category, StandardCharsets.UTF_8));
        String defaultSort = q.isEmpty() ? "name" : "relevance";
        if (!defaultSort.equals(sort)) parts.add("sort=" + sort);
        return "/services" + (parts.isEmpty() ? "" : "?" + String.join("&", parts));
    }
}
