package botsarena.storage;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class EloTest {

    @Test
    void winAgainstAnEqualOpponentIsWorthHalfOfTheMaximum() {
        assertEquals(16, Elo.gain(1000, 1000, 1), 0.001);
        assertEquals(-16, Elo.gain(1000, 1000, 0), 0.001);
        assertEquals(0, Elo.gain(1000, 1000, 0.5), 0.001);
    }

    @Test
    void beatingAStrongerOpponentIsWorthMore() {
        assertEquals(2.909, Elo.gain(1400, 1000, 1), 0.001);
        assertEquals(29.091, Elo.gain(1000, 1400, 1), 0.001);
    }

    @Test
    void drawFavoursTheWeakerPlayer() {
        assertTrue(Elo.gain(1000, 1400, 0.5) > 0);
        assertTrue(Elo.gain(1400, 1000, 0.5) < 0);
    }

    @Test
    void onePlayerGainsExactlyWhatTheOtherLoses() {
        assertEquals(0, Elo.gain(1234, 1077, 1) + Elo.gain(1077, 1234, 0), 1e-9);
    }
}
