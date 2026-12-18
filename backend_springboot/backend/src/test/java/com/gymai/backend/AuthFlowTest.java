package com.gymai.backend;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

import com.gymai.backend.entity.User;

/** Sign-up, sign-in and the profile - the first things anyone trying the app will do. */
class AuthFlowTest extends AbstractApiTest {

    private static final String REGISTER_JSON = """
        {"firstName":"Jane","lastName":"Doe","userName":"janedoe","email":"Jane.Doe@Example.com",
         "password":"supersecret1","height":170,"weight":65,"goalWeight":60,
         "userGoal":"CUTTING","skillLevel":"BEGINNER","dob":"1998-05-17"}
        """;

    private ResultActions register(String body) throws Exception {
        return mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private ResultActions login(String identifier, String password) throws Exception {
        return mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
            .content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(identifier, password)));
    }

    @Test
    void registeringReturnsATokenThatWorks() throws Exception {
        String response = register(REGISTER_JSON)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.token").isNotEmpty())
            .andReturn().getResponse().getContentAsString();
        String token = json.readTree(response).get("token").asText();

        mvc.perform(get("/api/users/me").header("Authorization", "Bearer " + token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.email").value("jane.doe@example.com"))
            .andExpect(jsonPath("$.userName").value("janedoe"))
            .andExpect(content().string(not(containsString("passwordHash"))))
            .andExpect(content().string(not(containsString("supersecret1"))));
    }

    @Test
    void duplicateEmailOrUsernameIsRejectedWithAClientError() throws Exception {
        register(REGISTER_JSON).andExpect(status().isOk());
        register(REGISTER_JSON).andExpect(status().isBadRequest());
        register(REGISTER_JSON.replace("Jane.Doe@Example.com", "other@example.com"))
            .andExpect(status().isBadRequest());
    }

    @Test
    void invalidRegistrationShowsFieldErrors() throws Exception {
        register(REGISTER_JSON.replace("supersecret1", "short"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errors.password").exists());
        register(REGISTER_JSON.replace("janedoe", "bad name!"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errors.userName").exists());
    }

    @Test
    void availabilityCheckReportsTakenNames() throws Exception {
        mvc.perform(get("/api/auth/check-availability").param("email", "jane.doe@example.com").param("userName", "janedoe"))
            .andExpect(jsonPath("$.emailAvailable").value(true))
            .andExpect(jsonPath("$.usernameAvailable").value(true));
        register(REGISTER_JSON).andExpect(status().isOk());
        mvc.perform(get("/api/auth/check-availability").param("email", "Jane.Doe@Example.com").param("userName", "janedoe"))
            .andExpect(jsonPath("$.emailAvailable").value(false))
            .andExpect(jsonPath("$.usernameAvailable").value(false));
    }

    @Test
    void canLogInWithEmailUsernameOrDifferentlyCasedEmail() throws Exception {
        register(REGISTER_JSON).andExpect(status().isOk());
        login("jane.doe@example.com", "supersecret1").andExpect(status().isOk()).andExpect(jsonPath("$.token").isNotEmpty());
        login("Jane.Doe@Example.com", "supersecret1").andExpect(status().isOk());
        login("janedoe", "supersecret1").andExpect(status().isOk());
        login("  janedoe  ", "supersecret1").andExpect(status().isOk());
    }

    @Test
    void wrongPasswordOrUnknownUserIsA401WithTheSameMessage() throws Exception {
        register(REGISTER_JSON).andExpect(status().isOk());
        // 401 is what the login screen turns into "Invalid email or password".
        String wrongPassword = login("janedoe", "not-the-password").andExpect(status().isUnauthorized())
            .andReturn().getResponse().getContentAsString();
        String unknownUser = login("nobody-here", "whatever123").andExpect(status().isUnauthorized())
            .andReturn().getResponse().getContentAsString();
        assertEquals(json.readTree(wrongPassword).get("error"), json.readTree(unknownUser).get("error"));
    }

    @Test
    void blankLoginFieldsAreABadRequest() throws Exception {
        login("", "").andExpect(status().isBadRequest());
    }

    @Test
    void profileUpdatesChangeOnlyWhitelistedFields() throws Exception {
        User u = newUser("Pat");
        String originalEmail = u.getEmail();

        mvc.perform(put("/api/users/me").header("Authorization", bearer(u)).contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"id":99999,"email":"hijack@example.com","userName":"hijacked","firstName":"Patricia",
                     "lastName":"Updated","height":171,"weight":70,"goalWeight":65,
                     "userGoal":"BULKING","skillLevel":"ADVANCED_LIFTER",
                     "profilePictureUrl":"/etc/passwd"}
                    """))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.firstName").value("Patricia"))
            .andExpect(jsonPath("$.userGoal").value("BULKING"));

        User after = users.findById(u.getId()).orElseThrow();
        assertEquals(originalEmail, after.getEmail());
        assertEquals(u.getUserName(), after.getUserName());
        assertEquals(null, after.getProfilePictureUrl());
    }
}
