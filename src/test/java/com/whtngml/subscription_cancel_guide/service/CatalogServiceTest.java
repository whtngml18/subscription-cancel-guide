package com.whtngml.subscription_cancel_guide.service;

import com.whtngml.subscription_cancel_guide.domain.*;
import com.whtngml.subscription_cancel_guide.dto.CatalogQuery;
import com.whtngml.subscription_cancel_guide.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Set;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest @Transactional
class CatalogServiceTest {
    @Autowired CatalogService catalog;
    @Autowired SubscriptionRepository services;
    @Autowired SubscriptionPlanRepository plans;
    @Autowired ServiceSearchAliasRepository aliases;
    @Autowired CategoryRepository categories;
    Subscription alpha, beta, unknown;

    @BeforeEach void fixtures() {
        Category category = categories.save(new Category("검증 카테고리", "catalog-test"));
        alpha = services.save(new Subscription(category, "검증 가", "catalog-alpha", null, null, null));
        beta = services.save(new Subscription(category, "검증 나", "catalog-beta", null, null, null));
        unknown = services.save(new Subscription(category, "검증 다", "catalog-unknown", null, null, null));
        alpha.updateDetails(Set.of(), null, Difficulty.HARD, null, null);
        beta.updateDetails(Set.of(), null, Difficulty.EASY, null, null);
        price(alpha, "120000", BillingPeriod.YEARLY, "10000", true);
        price(beta, "20000", BillingPeriod.MONTHLY, "20000", true);
        price(alpha, "999999", BillingPeriod.MONTHLY, "999999", false);
        alias(alpha, SearchAliasType.DOMAIN, "example.com");
        alias(alpha, SearchAliasType.SERVICE_NAME, "Alpha App");
        alias(alpha, SearchAliasType.MERCHANT, "공통 가맹점");
        alias(beta, SearchAliasType.MERCHANT, "공통 가맹점");
        alias(beta, SearchAliasType.PAYMENT_PROVIDER, "검증 페이");
    }
    private void alias(Subscription s, SearchAliasType type, String value) {
        ServiceSearchAlias alias = new ServiceSearchAlias(s); alias.update(type, value); aliases.save(alias);
    }
    private void price(Subscription s, String amount, BillingPeriod period, String monthly, boolean active) {
        SubscriptionPlan plan = new SubscriptionPlan(s);
        plan.update("검증 상품", new BigDecimal(amount), "KRW", period, new BigDecimal(monthly),
                "https://example.com", LocalDate.now(), "", active); plans.save(plan);
    }
    @Test void searchesAllCategoriesAndNames() {
        assertEquals(alpha.getId(), catalog.search(new CatalogQuery("  ALPHA  APP ", "wrong-category", "name")).getFirst().id());
        assertEquals(alpha.getId(), catalog.search(new CatalogQuery("catalog-alpha", null, "name")).getFirst().id());
        assertEquals(1, catalog.search(new CatalogQuery("검증 가", null, "name")).size());
        assertEquals(2, catalog.search(new CatalogQuery("공통가맹점", null, "name")).size());
        assertEquals(beta.getId(), catalog.search(new CatalogQuery("검증페이", null, "name")).getFirst().id());
        assertTrue(catalog.search(new CatalogQuery("<script>alert(1)</script>", null, "name")).isEmpty());
    }
    @Test void domainUsesHostBoundariesAndNeverFetchesInput() {
        assertEquals(alpha.getId(), catalog.search(new CatalogQuery("https://WWW.EXAMPLE.COM/bill?id=1", null, "name")).getFirst().id());
        assertEquals(1, catalog.search(new CatalogQuery("pay.example.com", null, "name")).size());
        assertTrue(catalog.search(new CatalogQuery("https://example.com.evil.test", null, "name")).isEmpty());
        assertTrue(catalog.search(new CatalogQuery("https://evil.test/?q=example.com", null, "name")).isEmpty());
        assertTrue(catalog.search(new CatalogQuery("https://example.com@evil.test", null, "name")).isEmpty());
    }
    @Test void nameWithDotIsStillFoundByName() {
        Subscription dotted = services.save(new Subscription(alpha.getCategory(), "D.Point", "catalog-dpoint", null, null, null));
        assertEquals(dotted.getId(), catalog.search(new CatalogQuery("d.point", null, "name")).getFirst().id());
        assertTrue(catalog.search(new CatalogQuery("https://d.point", null, "name")).isEmpty());
    }
    @Test void sortsMonthlyEquivalentsAndUnknownValuesLast() {
        var query = new CatalogQuery("", "catalog-test", "price-asc");
        var result = catalog.search(query);
        assertEquals(alpha.getId(), result.getFirst().id());
        assertEquals(0, new BigDecimal("10000").compareTo(result.getFirst().minMonthlyKrw()));
        assertEquals(unknown.getId(), result.getLast().id());
        assertEquals(beta.getId(), catalog.search(new CatalogQuery("", "catalog-test", "price-desc")).getFirst().id());
        assertEquals(beta.getId(), catalog.search(new CatalogQuery("", "catalog-test", "easy")).getFirst().id());
        assertEquals(alpha.getId(), catalog.search(new CatalogQuery("", "catalog-test", "hard")).getFirst().id());
        assertEquals(unknown.getId(), catalog.search(new CatalogQuery("", "catalog-test", "hard")).getLast().id());
        assertEquals("name", new CatalogQuery(null, null, "invalid").sort());
    }
    @Test void samePriceFallsBackToKoreanNameOrder() {
        Subscription later = services.save(new Subscription(alpha.getCategory(), "검증 라", "catalog-later", null, null, null));
        price(later, "10000", BillingPeriod.MONTHLY, "10000", true);
        var result = catalog.search(new CatalogQuery("", "catalog-test", "price-asc"));
        assertEquals(alpha.getId(), result.get(0).id());
        assertEquals(later.getId(), result.get(1).id());
    }
    @Test void categoryFiltersOnlyWithoutSearchTerm() {
        Category other = categories.save(new Category("다른 검증", "catalog-other"));
        services.save(new Subscription(other, "검증 마", "catalog-other-one", null, null, null));
        assertEquals(3, catalog.search(new CatalogQuery("", "catalog-test", "name")).size());
        assertEquals(1, catalog.search(new CatalogQuery("검증 마", "catalog-test", "name")).size());
    }
}
