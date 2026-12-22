// A complete bot in plain JavaScript (Node.js 22 or newer, no libraries).
// Start the arena, then: node examples/bot.mjs my-bot
const name = process.argv[2] ?? 'js-bot';
const url = process.env.ARENA_URL ?? 'ws://localhost:7070/bot';
const key = process.env.BOT_KEY ?? 'local-only-key';

const MOVES = { UP: [0, -1], DOWN: [0, 1], LEFT: [-1, 0], RIGHT: [1, 0] };

/** Prefers a neighbouring cell it does not own; otherwise moves at random. */
function chooseMove({ you, rows, positionA, positionB }) {
    const { x, y } = you === 'A' ? positionA : positionB;
    const possible = Object.keys(MOVES).filter(move => {
        const [dx, dy] = MOVES[move];
        return rows[y + dy]?.[x + dx] !== undefined;
    });
    const useful = possible.filter(move => {
        const [dx, dy] = MOVES[move];
        return rows[y + dy][x + dx] !== you;
    });
    const options = useful.length > 0 ? useful : possible;
    return options[Math.floor(Math.random() * options.length)];
}

const socket = new WebSocket(url);
const send = message => socket.send(JSON.stringify(message));

socket.onopen = () => send({ type: 'hello', name, key });
socket.onclose = () => console.log('Disconnected');
socket.onmessage = event => {
    const message = JSON.parse(event.data);
    switch (message.type) {
        case 'turn':
            send({ type: 'move', matchId: message.matchId, turn: message.turn, move: chooseMove(message) });
            break;
        case 'ping':
            send({ type: 'pong' });
            break;
        case 'end':
            console.log(`${message.result} (${message.reason})`);
            break;
        case 'error':
            console.log(`Rejected: ${message.message}`);
            break;
    }
};
