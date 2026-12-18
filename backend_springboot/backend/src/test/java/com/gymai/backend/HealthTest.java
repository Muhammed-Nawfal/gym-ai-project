package com.gymai.backend;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;

/** The hosting platform and the web app call this without logging in. */
class HealthTest extends AbstractApiTest {

    @Test
    void healthEndpointIsPublic() throws Exception {
        mvc.perform(get("/api/health"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("UP"));
    }

    @Test
    void otherEndpointsStillRequireLogin() throws Exception {
        mvc.perform(get("/api/users/me"))
            .andExpect(status().isForbidden());
    }
}
