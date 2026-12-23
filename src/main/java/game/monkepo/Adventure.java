package game.monkepo;

import java.util.List;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.*;

@Service
public class Adventure {
    public record Save(World.Cell position, long version, boolean finished, long steps) {}

    private final World world = World.DEMO;
    private final SaveMapper saves;
    private final PlayerSessions sessions;

    public Adventure(SaveMapper saves, PlayerSessions sessions) {
        this.saves = saves;
        this.sessions = sessions;
    }

    public Save load(String header) {
        return read(sessions.requirePlayer(header));
    }

    private Save read(String name) {
        var row = saves.load(name);
        if (row == null) throw new ResponseStatusException(NOT_FOUND, "尚未创建进度");
        return view(row.position(), row.version(), row.steps());
    }

    @Transactional
    public Save start(String header, long version) {
        String name = sessions.lockPlayer(header);
        if (version != 0) return replace(name, version, world.start(), 0);
        try {
            saves.create(name, world.start());
        } catch (DuplicateKeyException e) {
            throw stale();
        }
        return view(world.start(), 1, 0);
    }

    @Transactional
    public Save move(String header, long version, List<World.Direction> directions) {
        // Lock the session owner before reading progress. Login and logout update this same row.
        String name = sessions.lockPlayer(header);
        Save before = read(name);
        if (before.version() != version) throw stale();
        if (before.finished()) throw new ResponseStatusException(CONFLICT, "已到达终点，请重置地图");

        // Never persist intermediate positions or accept client-provided coordinates.
        World.Cell at = before.position();
        for (var direction : directions) {
            if (at.equals(world.goal())) throw invalid("不能越过终点");
            at = at.neighbor(direction);
            if (!world.walkable(at)) throw invalid("路径经过障碍或地图边界");
        }
        return replace(name, version, at, before.steps() + directions.size());
    }

    private Save replace(String name, long version, World.Cell at, long steps) {
        if (saves.replace(name, version, at, steps) != 1) throw stale();
        return view(at, version + 1, steps);
    }

    private Save view(World.Cell at, long version, long steps) {
        return new Save(at, version, at.equals(world.goal()), steps);
    }

    private static ResponseStatusException stale() {
        return new ResponseStatusException(CONFLICT, "存档已更新，请重新读取");
    }

    private static ResponseStatusException invalid(String reason) {
        return new ResponseStatusException(UNPROCESSABLE_CONTENT, reason);
    }
}
