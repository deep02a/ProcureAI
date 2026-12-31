package com.procureai.auth.account;

import com.procureai.auth.security.CsrfController;
import com.procureai.auth.security.WebSecurityConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.security.autoconfigure.UserDetailsServiceAutoConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(excludeAutoConfiguration = UserDetailsServiceAutoConfiguration.class,
    controllers = {RegistrationController.class, CsrfController.class})
@Import(WebSecurityConfiguration.class)
class RegistrationControllerTest {
    private static final String BODY = """
        {"organizationName":"Acme","name":"Alex","email":"alex@example.org","password":"test phrase for signup"}
        """;

    @Autowired MockMvc mvc;
    @Autowired JsonMapper json;
    @MockitoBean OrganizationRegistrationService registration;

    private MockHttpServletRequestBuilder signup(String body) {
        return post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON).content(body);
    }

    @Test
    void requiresTheTokenAndItsOriginalSession() throws Exception {
        var bootstrap = mvc.perform(get("/api/v1/auth/csrf"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.headerName").value("X-CSRF-TOKEN"))
            .andExpect(jsonPath("$.token").isNotEmpty())
            .andReturn();
        var session = (MockHttpSession) bootstrap.getRequest().getSession(false);
        var token = json.readTree(bootstrap.getResponse().getContentAsString()).get("token").asString();

        mvc.perform(signup(BODY).header("X-CSRF-TOKEN", token))
            .andExpect(status().isForbidden());
        mvc.perform(signup(BODY).session(session))
            .andExpect(status().isForbidden());
        verifyNoInteractions(registration);

        when(registration.register("Acme", "Alex", "alex@example.org", "test phrase for signup"))
            .thenReturn(new OrganizationRegistrationService.RegisteredOrganization(11L, 12L));
        mvc.perform(signup(BODY).session(session).header("X-CSRF-TOKEN", token))
            .andExpect(status().isCreated())
            .andExpect(content().json("""
                {"organizationId":"11","userId":"12"}
                """, JsonCompareMode.STRICT));
    }

    @ParameterizedTest
    @ValueSource(strings = {"organizationId", "roles", "status"})
    void rejectsCallerControlledAccountFields(String field) throws Exception {
        var extra = BODY.replace("{", "{\"" + field + "\":\"test\",");
        mvc.perform(signup(extra).with(csrf()))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("INVALID_BODY"));
        verifyNoInteractions(registration);
    }

    @Test
    void validatesBeforeCallingService() throws Exception {
        mvc.perform(signup(BODY.replace("alex@example.org", "invalid")).with(csrf()))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.status").value(400))
            .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
            .andExpect(jsonPath("$.errors[0].field").value("email"));
        verifyNoInteractions(registration);
    }

    @Test
    void malformedJsonReturnsOnlyASafeBodyError() throws Exception {
        var broken = BODY.substring(0, BODY.lastIndexOf('}'));
        mvc.perform(signup(broken).with(csrf()))
            .andExpect(status().isBadRequest())
            .andExpect(content().json("""
                {"status":400,"code":"INVALID_BODY","errors":[
                    {"field":"body","message":"Check the JSON format and field names"}
                ]}
                """, JsonCompareMode.STRICT));
        verifyNoInteractions(registration);
    }

    @Test
    void reportsAllInvalidFieldsRegardlessOfValidationOrder() throws Exception {
        var invalid = BODY.replace("Alex", " ").replace("alex@example.org", "invalid");
        mvc.perform(signup(invalid).with(csrf()))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
            .andExpect(jsonPath("$.errors[*].field", containsInAnyOrder("name", "email")));
        verifyNoInteractions(registration);
    }

    @Test
    void unsupportedContentTypeKeepsItsOwnStatus() throws Exception {
        mvc.perform(signup(BODY).contentType(MediaType.TEXT_PLAIN).with(csrf()))
            .andExpect(status().isUnsupportedMediaType());
        verifyNoInteractions(registration);
    }

    @Test
    void rejectedPasswordsNeverAppearInTheResponseOrDtoString() throws Exception {
        when(registration.register(any(), any(), any(), any()))
            .thenThrow(new OrganizationRegistrationService.InvalidPassword());
        var result = mvc.perform(signup(BODY).with(csrf()))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.status").value(400))
            .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
            .andExpect(jsonPath("$.errors[0].field").value("password"))
            .andReturn();
        var request = json.readValue(BODY, RegistrationRequest.class);
        assertThat(result.getResponse().getContentAsString()).doesNotContain(request.password());
        assertThat(request.toString()).doesNotContain(request.password());
        assertThat(json.writeValueAsString(request)).doesNotContain(request.password());
    }

    @Test
    void unrelatedPathsAreClosedByDefault() throws Exception {
        mvc.perform(get("/api/v1/users/me")).andExpect(status().isUnauthorized());
    }
}
