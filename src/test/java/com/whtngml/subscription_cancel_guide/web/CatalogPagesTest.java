package com.whtngml.subscription_cancel_guide.web;

import com.whtngml.subscription_cancel_guide.domain.Subscription;
import com.whtngml.subscription_cancel_guide.repository.SubscriptionRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest @AutoConfigureMockMvc
class CatalogPagesTest {
 @Autowired MockMvc mvc; @Autowired SubscriptionRepository services;
 @Test void pageShowsThreeColumnCatalogAndSearchForm() throws Exception {
   mvc.perform(get("/services")).andExpect(status().isOk()).andExpect(view().name("services"))
       .andExpect(content().string(org.hamcrest.Matchers.containsString("서비스 찾기")))
       .andExpect(content().string(org.hamcrest.Matchers.containsString("catalog-grid")));
 }
 @Test void cardEndpointUsesSameCatalogQuery() throws Exception {
   Subscription netflix=services.findBySlug("netflix").orElseThrow();
   mvc.perform(get("/services/cards").param("q",netflix.getName()).param("category","wrong"))
       .andExpect(status().isOk()).andExpect(view().name("fragments/catalog :: cards"))
       .andExpect(content().string(org.hamcrest.Matchers.containsString(netflix.getName())))
       .andExpect(content().string(org.hamcrest.Matchers.containsString("가격 확인 필요")));
 }
 @Test void oldPublicRoutesRemainAvailable() throws Exception {
   mvc.perform(get("/")).andExpect(status().isOk());
   mvc.perform(get("/search")).andExpect(status().is3xxRedirection());
 }
}
