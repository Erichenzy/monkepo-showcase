package game.monkepo;

import org.apache.ibatis.annotations.*;

@Mapper
public interface PlayerMapper {
    @Insert("INSERT INTO demo_players(username,password_hash) VALUES(#{name},#{hash})")
    void create(String name, String hash);

    @Select("SELECT password_hash FROM demo_players WHERE username=#{name}")
    String password(String name);

    @Update("UPDATE demo_players SET token_hash=#{hash}, expires_at=#{expires} WHERE username=#{name}")
    void login(String name, String hash, long expires);

    @Select("SELECT username FROM demo_players WHERE token_hash=#{hash} AND expires_at > #{now}")
    String owner(String hash, long now);

    @Select("SELECT username FROM demo_players WHERE token_hash=#{hash} AND expires_at > #{now} FOR UPDATE")
    String lockOwner(String hash, long now);

    @Update("UPDATE demo_players SET token_hash=NULL, expires_at=NULL WHERE token_hash=#{hash}")
    void logout(String hash);
}
