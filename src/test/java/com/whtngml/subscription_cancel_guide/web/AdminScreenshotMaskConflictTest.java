package com.whtngml.subscription_cancel_guide.web;

import com.whtngml.subscription_cancel_guide.domain.SubmissionScreenshot;
import com.whtngml.subscription_cancel_guide.mask.ScreenshotMasker;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;

// 다른 탭이 먼저 고쳐 저장이 거절되면 오류 화면 대신 새로고침 안내를 보여 준다
@SpringBootTest
@AutoConfigureMockMvc
@WithMockUser(roles = "ADMIN")
class AdminScreenshotMaskConflictTest {

    private static final String BASE = "/admin/submissions/7/screenshots/1/masks";
    private static final String MESSAGE = "다른 곳에서 먼저 바뀌었어요. 새로고침한 뒤 다시 해 주세요.";

    @Autowired MockMvc mvc;
    @MockitoBean ScreenshotMasker masker;

    private static ObjectOptimisticLockingFailureException stale() {
        return new ObjectOptimisticLockingFailureException(SubmissionScreenshot.class, 1L);
    }

    @Test
    void staleEditsShowRefreshMessage() throws Exception {
        when(masker.verify(anyLong(), anyInt(), anyInt())).thenThrow(stale());
        doThrow(stale()).when(masker).addManual(anyLong(), anyInt(), anyInt(), anyInt(), anyInt(), anyInt());
        doThrow(stale()).when(masker).redetect(anyLong(), anyInt());
        doThrow(stale()).when(masker).retry(anyLong(), anyInt());

        mvc.perform(post(BASE + "/0/verify").with(csrf()))
                .andExpect(redirectedUrl(BASE)).andExpect(flash().attribute("error", MESSAGE));
        mvc.perform(post(BASE + "/add").with(csrf()).param("x", "1").param("y", "1").param("width", "9").param("height", "9"))
                .andExpect(redirectedUrl(BASE)).andExpect(flash().attribute("error", MESSAGE));
        mvc.perform(post(BASE + "/redetect").with(csrf()))
                .andExpect(redirectedUrl(BASE)).andExpect(flash().attribute("error", MESSAGE));
        mvc.perform(post(BASE + "/retry").with(csrf()))
                .andExpect(redirectedUrl(BASE)).andExpect(flash().attribute("error", MESSAGE));
    }
}
