package game.monkepo;

import game.monkepo.World.Direction;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.List;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
public class GameController {
    private final Adventure adventure;

    public GameController(Adventure adventure) {
        this.adventure = adventure;
    }

    public record Start(@NotNull @PositiveOrZero Long version) {}

    public record Move(@NotNull @Positive Long version, Direction direction,
                       @Size(min=1, max=World.MAX_BATCH) List<@NotNull Direction> directions) {
        @AssertTrue public boolean isSingleOrBatch() {
            return (direction == null) != (directions == null);
        }

        List<Direction> path() {
            return direction == null ? directions : List.of(direction);
        }
    }

    @GetMapping("/world")
    public World world() { return World.DEMO; }

    @GetMapping("/save")
    public Adventure.Save load(@RequestHeader(value="Authorization",required=false) String header) {
        return adventure.load(header);
    }

    @PutMapping("/save")
    public Adventure.Save start(@RequestHeader(value="Authorization",required=false) String header,
                                @Valid @RequestBody Start body) {
        return adventure.start(header, body.version());
    }

    @PostMapping("/moves")
    public Adventure.Save move(@RequestHeader(value="Authorization",required=false) String header,
                               @Valid @RequestBody Move body) {
        return adventure.move(header, body.version(), body.path());
    }
}
