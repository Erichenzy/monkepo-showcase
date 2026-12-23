package game.monkepo;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:showcase_test;MODE=MySQL;DATABASE_TO_LOWER=TRUE",
        "spring.datasource.username=sa",
        "spring.datasource.password="
})
class ServerTest {
    private static final String SAVE = "/api/save";
    private static final String MOVES = "/api/moves";
    private static final String REGISTER = "/api/auth/register";
    private static final String LOGIN = "/api/auth/login";
    private static final Adventure.Save START = at(0, 4, 1, 0, false);

    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate db;
    private MockMvc mvc;

    @BeforeEach
    void setUp(@Autowired WebApplicationContext context, @Autowired ApiCachePolicy cache) {
        mvc = MockMvcBuilders.webAppContextSetup(context).addFilters(cache).build();
    }

    @Test
    void credentialsAreValidatedBeforeHashingAndNamesAreCaseInsensitive() throws Exception {
        var password = UUID.randomUUID().toString();
        send(post(REGISTER), null, credentials("ab", password), 400);
        send(post(REGISTER), null, credentials("invalid", "short"), 400);
        send(post(REGISTER), null, credentials("invalid", "山".repeat(25)), 400);
        send(post(REGISTER), null, credentials("Explorer", password), 201);
        send(post(REGISTER), null, credentials("explorer", password), 409);
        send(post(LOGIN), null, credentials("explorer", password + "x"), 401);
        login(credentials("EXPLORER", password));
        assertThat(db.queryForObject("SELECT password_hash FROM demo_players WHERE username = ?",
                String.class, "explorer")).startsWith("$2").doesNotContain(password);
    }

    @Test
    void newLoginAndLogoutRevokeTokensWithoutLosingProgress() throws Exception {
        send(get(SAVE), null, null, 401);
        send(get(SAVE), "invalid", null, 401);
        var account = register("traveller");
        var first = login(account);
        send(get(SAVE), first, null, 404);
        assertThat(start(first, 0)).isEqualTo(START);
        var second = login(account);
        assertThat(second).isNotEqualTo(first);
        send(get(SAVE), first, null, 401);
        send(post(MOVES), first, path(1, "UP"), 401);
        assertThat(load(second)).isEqualTo(START);
        send(post("/api/auth/logout"), second, null, 204);
        send(get(SAVE), second, null, 401);
        assertThat(load(login(account))).isEqualTo(START);
    }

    @Test
    void expiredSessionCannotReadOrWrite() throws Exception {
        var token = login(register("expired"));
        assertThat(db.queryForObject("SELECT token_hash FROM demo_players WHERE username = ?",
                String.class, "expired")).isEqualTo(PlayerSessions.digest(token)).isNotEqualTo(token);
        db.update("UPDATE demo_players SET expires_at = 0 WHERE username = ?", "expired");
        send(get(SAVE), token, null, 401);
        send(put(SAVE), token, Map.of("version", 0), 401);
    }

    @Test
    void batchedAndSingleMovesReachTheSameCellWithIndependentRevisions() throws Exception {
        var batch = newGame("batch");
        var single = newGame("single");
        var up = Map.of("version", 1, "direction", "UP");
        send(post(MOVES), batch, up, 200);
        var response = send(post(MOVES), batch, path(2, "UP", "RIGHT", "RIGHT"), 200);
        assertThat(save(response)).isEqualTo(at(2, 2, 3, 4, false));
        assertThat(load(single)).isEqualTo(START);
        int revision = 1;
        for (String direction : List.of("UP", "UP", "RIGHT", "RIGHT")) {
            send(post(MOVES), single, Map.of("version", revision++, "direction", direction), 200);
        }
        assertThat(load(single)).isEqualTo(at(2, 2, 5, 4, false));
        assertThat(load(batch)).isEqualTo(save(response));
    }

    @Test
    void rejectsMalformedMovesAndClientSuppliedState() throws Exception {
        var token = newGame("validation");
        for (Object invalid : List.of(
                Map.of("version", 1),
                path(0, "UP"),
                path(1),
                path(1, "DIAGONAL"),
                path(1, "UP", "DOWN", "UP", "DOWN", "UP", "DOWN", "UP", "DOWN", "UP"),
                Map.of("version", 1, "direction", "UP", "directions", List.of("UP")),
                Map.of("version", 1, "direction", "UP", "position", Map.of("x", 6, "y", 0)))) {
            send(post(MOVES), token, invalid, 400);
        }
        send(put(SAVE), token, Map.of("version", -1), 400);
        assertThat(load(token)).isEqualTo(START);
    }

    @Test
    void wallOrBoundaryInvalidatesTheWholePath() throws Exception {
        var token = newGame("obstacle");
        send(post(MOVES), token, path(1, "UP", "RIGHT"), 422);
        send(post(MOVES), token, path(1, "UP", "LEFT"), 422);
        assertThat(load(token)).isEqualTo(START);
    }

    @Test
    void acceptsEightStepsButStopsAtGoalUntilVersionedReset() throws Exception {
        var token = newGame("summit");
        var route = path(1, "UP", "UP", "RIGHT", "RIGHT", "RIGHT", "UP", "UP", "RIGHT");
        send(post(MOVES), token, route, 200);
        send(post(MOVES), token, path(2, "RIGHT", "RIGHT", "LEFT"), 422);
        assertThat(load(token)).isEqualTo(at(4, 0, 2, 8, false));
        send(post(MOVES), token, path(2, "RIGHT", "RIGHT"), 200);
        send(post(MOVES), token, path(3, "LEFT"), 409);
        send(put(SAVE), token, Map.of("version", 0), 409);
        send(put(SAVE), token, Map.of("version", 2), 409);
        assertThat(load(token)).isEqualTo(at(6, 0, 3, 10, true));
        assertThat(start(token, 3)).isEqualTo(at(0, 4, 4, 0, false));
        send(post(MOVES), token, route, 409);
    }

    @Test
    void racingWritesFromOneRevisionCommitExactlyOnce() throws Exception {
        var token = newGame("race");
        var gate = new CyclicBarrier(2);
        // Each request runs on its own thread and database transaction.
        try (var pool = Executors.newFixedThreadPool(2)) {
            var up = pool.submit(() -> race(gate, token, "UP"));
            var right = pool.submit(() -> race(gate, token, "RIGHT"));
            int first = up.get(10, TimeUnit.SECONDS);
            int second = right.get(10, TimeUnit.SECONDS);
            assertThat(List.of(first, second)).containsExactlyInAnyOrder(200, 409);
            assertThat(load(token)).isEqualTo(first == 200
                    ? at(0, 3, 2, 1, false) : at(1, 4, 2, 1, false));
        }
    }

    private int race(CyclicBarrier gate, String token, String direction) throws Exception {
        var request = post(MOVES).header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(path(1, direction)));
        gate.await(5, TimeUnit.SECONDS);
        return mvc.perform(request).andReturn().getResponse().getStatus();
    }

    private static Map<String, String> credentials(String name, String password) {
        return Map.of("username", name, "password", password);
    }

    private Map<String, String> register(String name) throws Exception {
        var account = credentials(name, UUID.randomUUID().toString());
        send(post(REGISTER), null, account, 201);
        return account;
    }

    private String login(Map<String, String> account) throws Exception {
        var result = send(post(LOGIN), null, account, 200);
        return json.readTree(result.getContentAsByteArray()).get("token").asString();
    }

    private String newGame(String name) throws Exception {
        var token = login(register(name));
        assertThat(start(token, 0)).isEqualTo(START);
        return token;
    }

    private Adventure.Save start(String token, long version) throws Exception {
        return save(send(put(SAVE), token, Map.of("version", version), 200));
    }

    private Adventure.Save load(String token) throws Exception {
        return save(send(get(SAVE), token, null, 200));
    }

    private Adventure.Save save(MockHttpServletResponse response) {
        return json.readValue(response.getContentAsByteArray(), Adventure.Save.class);
    }

    private static Adventure.Save at(int x, int y, long version, long steps, boolean finished) {
        return new Adventure.Save(new World.Cell(x, y), version, finished, steps);
    }

    private static Map<String, Object> path(long version, String... directions) {
        return Map.of("version", version, "directions", directions);
    }

    private MockHttpServletResponse send(MockHttpServletRequestBuilder request,
                                         String token, Object body, int status) throws Exception {
        if (token != null) request.header("Authorization", "Bearer " + token);
        if (body != null) request.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(body));
        var result = mvc.perform(request).andReturn();
        var response = result.getResponse();
        assertThat(response.getStatus()).as("%s %s", result.getRequest().getMethod(),
                result.getRequest().getRequestURI()).isEqualTo(status);
        assertThat(response.getHeader("Cache-Control")).isEqualTo("no-store");
        if (status >= 400) {
            assertThat(json.readTree(response.getContentAsByteArray()).get("error").asString()).isNotBlank();
        }
        return response;
    }
}
