package game.monkepo;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.time.Duration;
import java.util.*;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.*;

@RestController
@RequestMapping("/api/auth")
public class Auth {
    private final PlayerMapper players;
    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder(11);
    private final SecureRandom random = new SecureRandom();
    private final String dummyHash = encoder.encode(UUID.randomUUID().toString());

    public Auth(PlayerMapper players) { this.players = players; }

    public record Credentials(@NotNull @Pattern(regexp="[a-zA-Z0-9_]{3,24}") String username,
                              @NotBlank @Size(min=8,max=72) String password) {
        String name() { return username.toLowerCase(Locale.ROOT); }
        void checkLength() {
            if (password.getBytes(StandardCharsets.UTF_8).length > 72)
                throw new ResponseStatusException(BAD_REQUEST, "密码最多 72 个 UTF-8 字节");
        }
        @Override public String toString() { return "Credentials[redacted]"; }
    }

    @PostMapping("/register")
    @ResponseStatus(CREATED)
    public Map<String,String> register(@Valid @RequestBody Credentials body) {
        body.checkLength();
        try {
            players.create(body.name(), encoder.encode(body.password()));
        } catch (DuplicateKeyException ex) {
            throw new ResponseStatusException(CONFLICT, "用户名已存在");
        }
        return Map.of("username", body.name());
    }

    @PostMapping("/login")
    public Map<String,Object> login(@Valid @RequestBody Credentials body) {
        body.checkLength();
        String hash = players.password(body.name());
        if (!encoder.matches(body.password(), hash == null ? dummyHash : hash) || hash == null)
            throw new ResponseStatusException(UNAUTHORIZED, "用户名或密码错误");
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String token = HexFormat.of().formatHex(bytes);
        long expires = System.currentTimeMillis() + Duration.ofHours(12).toMillis();
        players.login(body.name(), PlayerSessions.digest(token), expires);
        return Map.of("username", body.name(), "token", token, "expiresAt", expires);
    }

    @PostMapping("/logout")
    @ResponseStatus(NO_CONTENT)
    public void logout(@RequestHeader(value="Authorization",required=false) String header) {
        players.logout(PlayerSessions.tokenHash(header));
    }
}
