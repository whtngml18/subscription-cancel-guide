package com.whtngml.subscription_cancel_guide.web;

import com.whtngml.subscription_cancel_guide.repository.SubscriptionRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class CatalogMetadataWebTest {
    @Autowired MockMvc mvc;
    @Autowired SubscriptionRepository subscriptions;
    @Autowired JdbcTemplate jdbc;
    @Autowired jakarta.persistence.EntityManager em;

    private Long netflixId() { return subscriptions.findBySlug("netflix").orElseThrow().getId(); }

    @Test
    void existingServiceHasMetadataEditorEvenWhenNoPlansExist() throws Exception {
        mvc.perform(get("/admin/guides/{id}/catalog", netflixId()).with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("요금제와 검색 정보")));
    }

    @Test
    void savesOriginalAnnualAmountAndSearchDomain() throws Exception {
        Long id = netflixId();
        mvc.perform(post("/admin/guides/{id}/catalog", id).with(user("admin").roles("ADMIN")).with(csrf())
                        .param("plans[0].name", "연간 상품")
                        .param("plans[0].amount", "120000")
                        .param("plans[0].currency", "KRW")
                        .param("plans[0].period", "YEARLY")
                        .param("plans[0].sourceUrl", "https://example.com/pricing")
                        .param("plans[0].verifiedAt", "2026-12-01")
                        .param("plans[0].active", "true")
                        .param("aliases[0].type", "DOMAIN")
                        .param("aliases[0].value", "example.com"))
                .andExpect(status().is3xxRedirection());
        assertEquals(0, jdbc.queryForObject("select amount from subscription_plan where subscription_id = ?", java.math.BigDecimal.class, id)
                .compareTo(new java.math.BigDecimal("120000")));
        assertEquals("example.com", jdbc.queryForObject("select alias_value from service_search_alias where subscription_id = ?", String.class, id));
    }

    @Test
    void rejectsNegativeAmountAndPreservesTypedValues() throws Exception {
        mvc.perform(post("/admin/guides/{id}/catalog", netflixId()).with(user("admin").roles("ADMIN")).with(csrf())
                        .param("plans[0].name", "잘못된 가격 상품")
                        .param("plans[0].amount", "-1")
                        .param("plans[0].currency", "KRW")
                        .param("plans[0].period", "MONTHLY")
                        .param("plans[0].sourceUrl", "https://example.com/pricing")
                        .param("plans[0].verifiedAt", "2026-12-01"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("잘못된 가격 상품")))
                .andExpect(content().string(containsString("0 이상")));
        assertEquals(0, jdbc.queryForObject("select count(*) from subscription_plan where subscription_id = ?", Integer.class, netflixId()));
    }

    @Test
    void editsExistingPlanAndRemovesOmittedRows() throws Exception {
        Long id = netflixId();
        savesOriginalAnnualAmountAndSearchDomain();
        Long planId = jdbc.queryForObject("select id from subscription_plan where subscription_id = ?", Long.class, id);
        mvc.perform(post("/admin/guides/{id}/catalog", id).with(user("admin").roles("ADMIN")).with(csrf())
                        .param("plans[0].id", planId.toString())
                        .param("plans[0].name", "월간 상품")
                        .param("plans[0].amount", "13500")
                        .param("plans[0].currency", "KRW")
                        .param("plans[0].period", "MONTHLY")
                        .param("plans[0].sourceUrl", "https://example.com/pricing")
                        .param("plans[0].verifiedAt", "2026-12-01"))
                .andExpect(status().is3xxRedirection());
        em.flush();
        assertEquals("월간 상품", jdbc.queryForObject("select name from subscription_plan where id = ?", String.class, planId));
        assertEquals(0, jdbc.queryForObject("select monthly_equivalent_krw from subscription_plan where id = ?", java.math.BigDecimal.class, planId)
                .compareTo(new java.math.BigDecimal("13500")));
        assertEquals(0, jdbc.queryForObject("select count(*) from service_search_alias where subscription_id = ?", Integer.class, id));
    }

    @Test
    void deletingServiceRemovesItsPlansAndAliases() throws Exception {
        Long id = netflixId();
        savesOriginalAnnualAmountAndSearchDomain();
        mvc.perform(post("/admin/guides/{id}/delete", id).with(user("admin").roles("ADMIN")).with(csrf()))
                .andExpect(status().is3xxRedirection());
        em.flush();
        assertEquals(0, jdbc.queryForObject("select count(*) from subscription_plan where subscription_id = ?", Integer.class, id));
        assertEquals(0, jdbc.queryForObject("select count(*) from service_search_alias where subscription_id = ?", Integer.class, id));
        assertTrue(subscriptions.findById(id).isEmpty());
    }

    @Test
    void metadataNeedsAdminAndCsrf() throws Exception {
        mvc.perform(get("/admin/guides/{id}/catalog", netflixId())).andExpect(status().is3xxRedirection());
        mvc.perform(post("/admin/guides/{id}/catalog", netflixId()).with(user("admin").roles("ADMIN")))
                .andExpect(status().isForbidden());
    }
}

