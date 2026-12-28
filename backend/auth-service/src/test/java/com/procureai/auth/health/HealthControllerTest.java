package com.procureai.auth.health;

import com.procureai.auth.security.WebSecurityConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.security.autoconfigure.UserDetailsServiceAutoConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(excludeAutoConfiguration = UserDetailsServiceAutoConfiguration.class,
    controllers = HealthController.class)
@Import({HealthService.class, WebSecurityConfiguration.class})
class HealthControllerTest {
    @Test
    void returnsServiceHealth(@Autowired MockMvc mvc) throws Exception {
        mvc.perform(get("/api/v1/auth/health"))
            .andExpect(status().isOk())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("$.service").value("auth-service"))
            .andExpect(jsonPath("$.status").value("UP"))
            .andExpect(jsonPath("$.message").value("ProcureAI Auth Service is running"));
    }

    @Test
    void rejectsPost(@Autowired MockMvc mvc) throws Exception {
        mvc.perform(post("/api/v1/auth/health"))
            .andExpect(status().isMethodNotAllowed());
    }
}
