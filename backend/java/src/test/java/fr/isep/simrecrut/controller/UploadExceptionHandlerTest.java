package fr.isep.simrecrut.controller;

import static org.mockito.Mockito.mock;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import fr.isep.simrecrut.config.SecurityConfig;
import fr.isep.simrecrut.security.authentication.AuthenticationErrorHandler;
import fr.isep.simrecrut.security.authentication.JwtSessionAuthenticationConverter;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockServletContext;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.support.AnnotationConfigWebApplicationContext;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartHttpServletRequest;
import org.springframework.web.multipart.MultipartResolver;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

class UploadExceptionHandlerTest {
    private AnnotationConfigWebApplicationContext context;
    private MockMvc mvc;
    private static final String PATH = "/api/v1/candidate/cases/CASE/cv";

    @BeforeEach void start() {
        context = new AnnotationConfigWebApplicationContext();
        context.setServletContext(new MockServletContext());
        context.register(TestConfiguration.class);
        context.refresh();
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    @AfterEach void stop() { context.close(); }

    @Test void sizeRejectionBeforeHandlerSelectionReturnsJsonWithoutErrorDispatch() throws Exception {
        mvc.perform(post(PATH).with(user("candidate").roles("CANDIDATE"))
                        .contentType("multipart/form-data; boundary=test"))
                .andExpect(status().isPayloadTooLarge())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("code").value(413))
                .andExpect(jsonPath("message").value("The PDF must be 10 MB or smaller."))
                .andExpect(jsonPath("data.retryable").value(false));
    }

    @Test void uploadAdviceDoesNotBypassAuthenticationOrRoleChecks() throws Exception {
        mvc.perform(post(PATH).contentType("multipart/form-data; boundary=test"))
                .andExpect(status().isUnauthorized());
        mvc.perform(post(PATH).with(user("admin").roles("ADMIN"))
                        .contentType("multipart/form-data; boundary=test"))
                .andExpect(status().isForbidden());
    }

    @Configuration(proxyBeanMethods = false)
    @EnableWebMvc @EnableWebSecurity
    @Import({SecurityConfig.class, AuthenticationErrorHandler.class, UploadExceptionHandler.class, UploadEndpoint.class})
    static class TestConfiguration {
        @Bean ObjectMapper json() { return new ObjectMapper(); }
        @Bean JwtDecoder decoder() { return mock(JwtDecoder.class); }
        @Bean JwtSessionAuthenticationConverter converter() { return mock(JwtSessionAuthenticationConverter.class); }
        @Bean MultipartResolver multipartResolver() {
            return new MultipartResolver() {
                public boolean isMultipart(HttpServletRequest request) { return true; }
                public MultipartHttpServletRequest resolveMultipart(HttpServletRequest request) {
                    throw new MaxUploadSizeExceededException(10 * 1024 * 1024);
                }
                public void cleanupMultipart(MultipartHttpServletRequest request) { }
            };
        }
    }

    @RestController static class UploadEndpoint {
        @PostMapping(PATH) String upload() { throw new AssertionError("Oversized data reached the controller"); }
    }
}
