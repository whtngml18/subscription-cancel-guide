package com.whtngml.subscription_cancel_guide.dto;

import java.util.Set;

public record CatalogQuery(String q, String category, String sort) {
    public CatalogQuery {
        q = q == null ? "" : q.strip();
        if (q.length() > 250) q = q.substring(0, 250);
        category = category == null ? "" : category.strip();
        sort = sort != null && Set.of("name", "easy", "hard", "price-asc", "price-desc").contains(sort) ? sort : "name";
        // 검색은 선택했던 카테고리와 관계없이 모든 서비스에서 찾는다.
        if (!q.isEmpty()) category = "";
    }
}
