package com.example.news_aggregator;

import com.example.news_aggregator.model.Article;
import com.example.news_aggregator.repository.AppUserRepository;
import com.example.news_aggregator.service.AIFilteringService;
import com.example.news_aggregator.service.NewsFetcherService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class AuthFlowTest {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @MockitoBean NewsFetcherService news;
    @MockitoBean AIFilteringService ai;
    @Autowired AppUserRepository users;

    private String uniqueEmail() {
        return "reader-" + UUID.randomUUID() + "@example.com";
    }

    private String register(String email, String password) throws Exception {
        MvcResult res = mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(new Creds(email, password, "Reader"))))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode body = json.readTree(res.getResponse().getContentAsString());
        assertTrue(body.path("user").path("id").asText().length() > 10);
        return body.path("token").asText();
    }

    record Creds(String email, String password, String name) { }

    @Test
    void registerThenSignInAndReadOwnProfile() throws Exception {
        String email = uniqueEmail();
        String token = register(email, "correct horse");

        mvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(email))
                .andExpect(jsonPath("$.name").value("Reader"));

        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(new Creds(email.toUpperCase(), "correct horse", null))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty());
    }

    @Test
    void wrongPasswordAndUnknownEmailGetTheSameAnswer() throws Exception {
        String email = uniqueEmail();
        register(email, "correct horse");
        for (String who : List.of(email, uniqueEmail())) {
            mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                            .content(json.writeValueAsString(new Creds(who, "wrong pass", null))))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.error").value("Wrong email or password."));
        }
    }

    @Test
    void repeatedFailuresAreLockedOut() throws Exception {
        String email = uniqueEmail();
        register(email, "correct horse");
        for (int i = 0; i < 8; i++) {
            mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                    .content(json.writeValueAsString(new Creds(email, "guess " + i, null))));
        }
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(new Creds(email, "correct horse", null))))
                .andExpect(status().isTooManyRequests());
    }

    @Test
    void duplicateEmailAndWeakPasswordAreRejected() throws Exception {
        String email = uniqueEmail();
        register(email, "correct horse");
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(new Creds(email, "another pass", null))))
                .andExpect(status().isConflict());
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(new Creds(uniqueEmail(), "short", null))))
                .andExpect(status().isBadRequest());
    }

    @Test
    void preferencesNeedATokenAndBelongToItsOwner() throws Exception {
        mvc.perform(get("/api/preferences/me")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/auth/me").header("Authorization", "Bearer not-a-real-token"))
                .andExpect(status().isUnauthorized());

        String alice = register(uniqueEmail(), "alice password");
        String bob = register(uniqueEmail(), "bob password");

        mvc.perform(put("/api/preferences/me").header("Authorization", "Bearer " + alice)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"interests\":\"AI chips\",\"state\":\"{\\\"total\\\":3}\"}"))
                .andExpect(status().isOk());

        mvc.perform(get("/api/preferences/me").header("Authorization", "Bearer " + alice))
                .andExpect(jsonPath("$.interests").value("AI chips"))
                .andExpect(jsonPath("$.state").value("{\"total\":3}"));
        mvc.perform(get("/api/preferences/me").header("Authorization", "Bearer " + bob))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.interests").doesNotExist());
    }

    @Test
    void guestsGetNewsAndOnlySignedInUsersGetRanked() throws Exception {
        List<Article> stories = List.of(new Article());
        when(news.fetch("general", "us")).thenReturn(stories);
        when(ai.rankByPreferences(any(), anyString())).thenReturn(stories);

        mvc.perform(get("/api/news").param("ranked", "true")).andExpect(status().isOk());
        verify(ai, never()).rankByPreferences(any(), anyString());

        String token = register(uniqueEmail(), "ranked reader");
        mvc.perform(put("/api/preferences/me").header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content("{\"interests\":\"space\"}"));
        mvc.perform(get("/api/news").param("ranked", "true").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
        verify(ai).rankByPreferences(any(), eq("space"));
    }

    @Test
    void unknownRoutesAreDenied() throws Exception {
        MvcResult res = mvc.perform(get("/api/anything")).andReturn();
        assertTrue(res.getResponse().getStatus() == 401 || res.getResponse().getStatus() == 403);
        assertEquals(200, mvc.perform(get("/api/health")).andReturn().getResponse().getStatus());
    }

    @Test
    void aDeletedAccountsTokenCannotSaveAnything() throws Exception {
        String email = uniqueEmail();
        String token = register(email, "correct horse");
        users.delete(users.findByEmail(email).orElseThrow());
        mvc.perform(put("/api/preferences/me").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"interests\":\"AI chips\"}"))
                .andExpect(status().isUnauthorized());
    }
}
