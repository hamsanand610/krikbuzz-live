package com.krikbuzz.live.health;

import com.krikbuzz.live.config.SecurityConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.security.autoconfigure.UserDetailsServiceAutoConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = HealthController.class, excludeAutoConfiguration = UserDetailsServiceAutoConfiguration.class)
@Import(SecurityConfiguration.class)
class HealthContractTest {
    @Autowired
    private MockMvc mvc;

    @Test
    void anonymousGetReturnsOnlyTheOfficialStatus() throws Exception {
        mvc.perform(get("/api/health").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(content().json("{\"status\":\"ok\"}", JsonCompareMode.STRICT))
                .andExpect(header().doesNotExist("Set-Cookie"));
    }

    @Test
    void healthIsReadOnly() throws Exception {
        mvc.perform(post("/api/health").with(csrf())).andExpect(status().isForbidden());
    }

    @Test
    void otherRoutesRemainClosed() throws Exception {
        mvc.perform(get("/api/health/details")).andExpect(status().isForbidden());
    }
}
