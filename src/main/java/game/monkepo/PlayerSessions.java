package game.monkepo;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.UNAUTHORIZED;

@Service
public class PlayerSessions {
    private final PlayerMapper players;

    public PlayerSessions(PlayerMapper players) { this.players = players; }

    // The player row stays locked until the save commits.
    // A second device's login cannot slip between authentication and a write.
    String lockPlayer(String header) {
        return checked(players.lockOwner(tokenHash(header), System.currentTimeMillis()));
    }

    String requirePlayer(String header) {
        return checked(players.owner(tokenHash(header), System.currentTimeMillis()));
    }

    private static String checked(String name) {
        if (name == null) throw new ResponseStatusException(UNAUTHORIZED, "登录已失效");
        return name;
    }

    static String tokenHash(String header) {
        if (header == null || !header.matches("Bearer [0-9a-f]{64}"))
            throw new ResponseStatusException(UNAUTHORIZED, "请先登录");
        return digest(header.substring(7));
    }

    static String digest(String token) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(token.getBytes(StandardCharsets.US_ASCII)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }
}
