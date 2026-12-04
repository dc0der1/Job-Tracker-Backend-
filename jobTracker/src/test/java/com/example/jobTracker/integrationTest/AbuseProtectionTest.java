package com.example.jobTracker.integrationTest;

import com.example.jobTracker.repositories.IColumnRepository;
import com.example.jobTracker.repositories.IDocumentRepository;
import com.example.jobTracker.repositories.IFolderRepository;
import com.example.jobTracker.repositories.IJobRepository;
import com.example.jobTracker.repositories.IKanbanRepository;
import com.example.jobTracker.repositories.IUserRepository;
import com.example.jobTracker.security.RateLimitFilter;
import com.example.jobTracker.security.TurnstileVerifier;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.aot.DisabledInAotMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * The protections as configured in production: the frontend's shared secret,
 * rate limits, and Turnstile (against a local stand-in for Cloudflare).
 */
@SpringBootTest(properties = {"rate-limit.enabled=true", "api.proxy-secret=" + AbuseProtectionTest.SECRET})
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisabledInAotMode
class AbuseProtectionTest {

    static final String SECRET = "test-proxy-secret";
    /** Tokens the fake Cloudflare accepts. */
    static final String GOOD_TOKEN = "good-token";

    /** The form bodies Cloudflare received. */
    static final List<String> verifyRequests = new CopyOnWriteArrayList<>();

    /**
     * A local stand-in for Cloudflare, started on first use (not in a static
     * initializer: build-time test processing loads this class too, and a running
     * server would keep that JVM alive).
     */
    private static HttpServer cloudflare;

    private static synchronized HttpServer cloudflare() {
        if (cloudflare != null) return cloudflare;
        try {
            cloudflare = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        cloudflare.createContext("/siteverify", exchange -> {
            String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            verifyRequests.add(URLDecoder.decode(body, StandardCharsets.UTF_8));
            boolean ok = body.contains("secret=turnstile-secret") && body.contains("response=" + GOOD_TOKEN);
            byte[] json = (ok ? "{\"success\":true}" : "{\"success\":false,\"error-codes\":[\"invalid-input-response\"]}")
                    .getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, json.length);
            exchange.getResponseBody().write(json);
            exchange.close();
        });
        cloudflare.start();
        return cloudflare;
    }

    @DynamicPropertySource
    static void turnstile(DynamicPropertyRegistry registry) {
        registry.add("turnstile.secret-key", () -> "turnstile-secret");
        registry.add("turnstile.verify-url", () -> "http://127.0.0.1:" + cloudflare().getAddress().getPort() + "/siteverify");
    }

    @AfterAll
    static synchronized void stopCloudflare() {
        if (cloudflare != null) cloudflare.stop(0);
        cloudflare = null;
    }

    @Autowired private MockMvc mockMvc;
    @Autowired private IUserRepository userRepository;
    @Autowired private IKanbanRepository kanbanRepository;
    @Autowired private IColumnRepository columnRepository;
    @Autowired private IJobRepository jobRepository;
    @Autowired private IDocumentRepository documentRepository;
    @Autowired private IFolderRepository folderRepository;

    private static int nextIp = 1;
    /** A fresh visitor address per test, so their limits don't interfere. */
    private String ip;

    @BeforeEach
    void setUp() {
        cleanUp();
        verifyRequests.clear();
        ip = "203.0.113." + nextIp++;
    }

    @AfterEach
    void cleanUp() {
        documentRepository.deleteAll();
        folderRepository.deleteAll();
        jobRepository.deleteAll();
        columnRepository.deleteAll();
        kanbanRepository.deleteAll();
        userRepository.deleteAll();
    }

    /** As the frontend sends it: with the secret and the visitor's address. */
    private MockHttpServletRequestBuilder fromFrontend(MockHttpServletRequestBuilder request, String visitorIp) {
        return request.header("X-Proxy-Secret", SECRET).header("X-Client-IP", visitorIp);
    }

    private MockHttpServletRequestBuilder register(int n, String token) {
        String body = "{\"username\":\"user" + n + "\",\"email\":\"user" + n + "@example.com\","
                + "\"password\":\"Secret#123\"" + (token == null ? "" : ",\"turnstileToken\":\"" + token + "\"") + "}";
        return fromFrontend(post("/api/user/register"), ip).contentType(MediaType.APPLICATION_JSON).content(body);
    }

    // ---------- Only the frontend ----------

    @Test
    void requestsWithoutTheSecretAreRefused() throws Exception {
        mockMvc.perform(get("/api/folder")).andExpect(status().isForbidden());
        mockMvc.perform(post("/api/user/login").header("X-Proxy-Secret", "wrong")
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
        assertEquals(0, userRepository.count());
    }

    // ---------- Turnstile ----------

    @Test
    void signUpNeedsAPassingHumanCheck_sentWithTheVisitorsAddress() throws Exception {
        mockMvc.perform(register(1, null))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.captcha").value(TurnstileVerifier.MISSING));
        mockMvc.perform(register(1, "bot-token"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.captcha").value(TurnstileVerifier.FAILED));
        assertEquals(0, userRepository.count());

        mockMvc.perform(register(1, GOOD_TOKEN)).andExpect(status().isCreated());
        assertEquals(1, userRepository.count());
        // Cloudflare was asked with the visitor's address, not the frontend server's.
        assertTrue(verifyRequests.getLast().contains("remoteip=" + ip), verifyRequests.getLast());
    }

    @Test
    void invalidFieldsAreReportedWithoutSpendingTheCheck() throws Exception {
        mockMvc.perform(fromFrontend(post("/api/user/register"), ip).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"ab\",\"email\":\"x@example.com\",\"password\":\"Secret#123\",\"turnstileToken\":\"" + GOOD_TOKEN + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.username").exists());
        assertTrue(verifyRequests.isEmpty());
    }

    // ---------- Rate limits ----------

    @Test
    void sixthSignUpInAnHourFromOneAddressIsRefused_butOthersCanStillSignUp() throws Exception {
        for (int n = 1; n <= 5; n++) mockMvc.perform(register(n, GOOD_TOKEN)).andExpect(status().isCreated());

        // One sign-up comes back every 12 minutes; the five above took a moment, so a bit less is left.
        String retryAfter = mockMvc.perform(register(6, GOOD_TOKEN))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$['" + RateLimitFilter.MESSAGE_KEY + "']").value(containsString("12 minutes")))
                .andReturn().getResponse().getHeader("Retry-After");
        int wait = Integer.parseInt(retryAfter);
        assertTrue(wait > 660 && wait <= 720, retryAfter);
        assertEquals(5, userRepository.count());

        ip = "198.51.100.7";
        mockMvc.perform(register(6, GOOD_TOKEN)).andExpect(status().isCreated());
    }

    @Test
    void passwordGuessingIsSlowedDown() throws Exception {
        for (int i = 0; i < 20; i++) {
            mockMvc.perform(fromFrontend(post("/api/user/login"), ip).contentType(MediaType.APPLICATION_JSON)
                            .content("{\"email\":\"victim@example.com\",\"password\":\"Guess#" + i + "a\"}"))
                    .andExpect(status().isBadRequest());
        }
        mockMvc.perform(fromFrontend(post("/api/user/login"), ip).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"victim@example.com\",\"password\":\"Guess#21a\"}"))
                .andExpect(status().isTooManyRequests());
    }

    @Test
    void aForgedClientIpWithoutTheSecretDoesntHelp() throws Exception {
        // Even with a made-up X-Client-IP, a direct call is refused outright.
        mockMvc.perform(post("/api/user/register").header("X-Client-IP", "10.9.8.7")
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
    }
}
