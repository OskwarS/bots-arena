package botsarena.server;

import static org.junit.jupiter.api.Assertions.*;

import botsarena.game.Move;
import botsarena.server.BotProtocol.Hello;
import botsarena.server.BotProtocol.MoveMessage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class BotProtocolTest {

    @Test
    void readsHello() throws Exception {
        assertEquals(new Hello("my_Bot-1", "secret"),
                BotProtocol.parse("{\"type\":\"hello\",\"name\":\"my_Bot-1\",\"key\":\"secret\"}"));
    }

    @Test
    void readsMove() throws Exception {
        assertEquals(new MoveMessage("m1", 7, Move.LEFT),
                BotProtocol.parse("{\"type\":\"move\",\"matchId\":\"m1\",\"turn\":7,\"move\":\"LEFT\"}"));
    }

    @Test
    void readsPong() throws Exception {
        assertEquals(new BotProtocol.Pong(), BotProtocol.parse("{\"type\":\"pong\"}"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "",
        "not json",
        "null",
        "[]",
        "{}",
        "{\"type\":\"dance\"}",
        "{\"type\":\"move\"}",
        "{\"type\":\"move\",\"matchId\":\"m1\",\"turn\":\"7\",\"move\":\"UP\"}",
        "{\"type\":\"move\",\"matchId\":\"m1\",\"turn\":99999999999,\"move\":\"UP\"}",
        "{\"type\":\"move\",\"matchId\":\"m1\",\"turn\":7,\"move\":\"up\"}",
        "{\"type\":\"move\",\"matchId\":\"m1\",\"turn\":7,\"move\":\"JUMP\"}",
        "{\"type\":\"move\",\"matchId\":\"m1\",\"turn\":7,\"move\":null}",
        "{\"type\":\"hello\",\"name\":\"bot\"}",
        "{\"type\":\"hello\",\"name\":\"\",\"key\":\"k\"}",
        "{\"type\":\"hello\",\"name\":\"<b>bot</b>\",\"key\":\"k\"}",
        "{\"type\":\"hello\",\"name\":\"a-name-longer-than-20-chars\",\"key\":\"k\"}"
    })
    void rejectsAnythingElse(String text) {
        assertThrows(ProtocolException.class, () -> BotProtocol.parse(text));
    }
}
