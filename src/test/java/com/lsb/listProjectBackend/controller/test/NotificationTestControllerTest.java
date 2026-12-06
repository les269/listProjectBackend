package com.lsb.listProjectBackend.controller.test;

import com.lsb.listProjectBackend.domain.common.NotificationCreateTO;
import com.lsb.listProjectBackend.service.common.NotificationService;
import com.lsb.listProjectBackend.utils.Global;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class NotificationTestControllerTest {
    private final NotificationService notifications = mock(NotificationService.class);
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new NotificationTestController(notifications)).build();

    @Test
    void createsChallengeNotificationWithDefaultUrl() throws Exception {
        mvc.perform(post("/api/test/notification").param("host", "anidb.net")).andExpect(status().isOk());

        ArgumentCaptor<NotificationCreateTO> event = ArgumentCaptor.forClass(NotificationCreateTO.class);
        verify(notifications).notify(event.capture());
        assertEquals(Global.NotificationType.CHALLENGE_REQUIRED, event.getValue().type());
        assertEquals("CHALLENGE_REQUIRED:anidb.net", event.getValue().dedupKey());
        assertEquals(Map.of("host", "anidb.net", "url", "https://anidb.net/"), event.getValue().params());
    }

    @Test
    void usesGivenUrl() throws Exception {
        mvc.perform(post("/api/test/notification").param("host", "anidb.net")
                .param("url", "https://anidb.net/anime/1")).andExpect(status().isOk());

        ArgumentCaptor<NotificationCreateTO> event = ArgumentCaptor.forClass(NotificationCreateTO.class);
        verify(notifications).notify(event.capture());
        assertEquals("https://anidb.net/anime/1", event.getValue().params().get("url"));
    }
}
