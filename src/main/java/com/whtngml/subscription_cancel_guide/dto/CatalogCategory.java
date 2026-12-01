package com.whtngml.subscription_cancel_guide.dto;

// 서비스 찾기 왼쪽 카테고리 메뉴 한 줄 (count: 그 카테고리의 서비스 수)
public record CatalogCategory(String slug, String name, long count) {
}
