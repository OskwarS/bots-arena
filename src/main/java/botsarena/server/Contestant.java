package botsarena.server;

/** What the matchmaker needs to know about a bot. */
interface Contestant {

    String name();

    boolean isConnected();
}
