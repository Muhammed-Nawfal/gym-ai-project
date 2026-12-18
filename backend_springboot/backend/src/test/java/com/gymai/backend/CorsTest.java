package com.gymai.backend;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** The web build runs in a browser, so every HTTP method the app uses must pass CORS preflight. */
class CorsTest extends AbstractApiTest {

    private static final String ALLOWED_ORIGIN = "http://localhost:4173"; // see application-test.properties

    @ParameterizedTest
    @ValueSource(strings = {"GET", "POST", "PUT", "PATCH", "DELETE"})
    void allowedOriginCanUseEveryMethodTheAppNeeds(String method) throws Exception {
        mvc.perform(options("/api/chats/1/messages/1/plan-applied")
                .header("Origin", ALLOWED_ORIGIN)
                .header("Access-Control-Request-Method", method)
                .header("Access-Control-Request-Headers", "authorization,content-type"))
            .andExpect(status().isOk())
            .andExpect(header().string("Access-Control-Allow-Origin", ALLOWED_ORIGIN));
    }

    @Test
    void unknownOriginsAreRejected() throws Exception {
        mvc.perform(options("/api/users/me")
                .header("Origin", "https://evil.example.com")
                .header("Access-Control-Request-Method", "GET"))
            .andExpect(status().isForbidden());
    }
}
