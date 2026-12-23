package game.monkepo;

import org.apache.ibatis.annotations.*;

@Mapper
public interface SaveMapper {
    record Snapshot(long version, int x, int y, long steps) {
        World.Cell position() { return new World.Cell(x, y); }
    }

    @Select("""
            SELECT revision, pos_x, pos_y, step_count
              FROM demo_saves WHERE username = #{name}
            """)
    Snapshot load(String name);

    @Insert("""
            INSERT INTO demo_saves (username, revision, pos_x, pos_y, step_count)
            VALUES (#{name}, 1, #{start.x}, #{start.y}, 0)
            """)
    void create(String name, World.Cell start);

    @Update("""
            UPDATE demo_saves
               SET revision = revision + 1, pos_x = #{at.x}, pos_y = #{at.y}, step_count = #{steps}
             WHERE username = #{name} AND revision = #{expected}
            """)
    int replace(String name, long expected, World.Cell at, long steps);
}
