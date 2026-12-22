'use strict';

const REASONS = {
    TURNS_PLAYED: 'pełny mecz',
    MISSED_TURNS: 'walkower: brak odpowiedzi',
    DISCONNECTED: 'walkower: rozłączenie',
};
const COLORS = { A: '#2f7ed8', B: '#e8833a', '.': '#262b34' };
const CELL = 16;

const byId = id => document.getElementById(id);

/** Text is always set with textContent, so a name containing HTML stays plain text. */
function element(tag, className, text) {
    const node = document.createElement(tag);
    if (className) node.className = className;
    if (text !== undefined) node.textContent = text;
    return node;
}

// --- Board ---

function createBoard() {
    const root = element('div', 'board');
    const players = element('div', 'players');
    const a = element('span', 'a');
    const b = element('span', 'b');
    players.append(a, b);
    const canvas = element('canvas');
    const status = element('p', 'status');
    root.append(players, canvas, status);

    function show(match, statusText, finished = false) {
        a.textContent = `${match.botA}: ${match.scoreA}`;
        b.textContent = `${match.botB}: ${match.scoreB}`;
        status.textContent = statusText;
        status.classList.toggle('finished', finished);
        draw(canvas, match);
    }
    return { root, show };
}

function draw(canvas, state) {
    const width = state.rows[0].length * CELL;
    const height = state.rows.length * CELL;
    if (canvas.width !== width || canvas.height !== height) {
        canvas.width = width;
        canvas.height = height;
    }
    const pen = canvas.getContext('2d');
    pen.fillStyle = '#14171c';
    pen.fillRect(0, 0, width, height);
    state.rows.forEach((row, y) => {
        for (let x = 0; x < row.length; x++) {
            pen.fillStyle = COLORS[row[x]];
            pen.fillRect(x * CELL, y * CELL, CELL - 1, CELL - 1);
        }
    });
    for (const position of [state.positionA, state.positionB]) {
        pen.beginPath();
        pen.arc((position.x + 0.5) * CELL - 0.5, (position.y + 0.5) * CELL - 0.5, CELL * 0.3, 0, 7);
        pen.fillStyle = '#ffffff';
        pen.fill();
    }
}

function resultText(match) {
    const winner = match.winner === 'A' ? match.botA : match.botB;
    const outcome = match.winner ? `Wygrywa ${winner}` : 'Remis';
    return `${outcome} (${REASONS[match.reason]})`;
}

// --- Live matches ---

/**
 * Every match keeps its place on the page. A finished board stays until a new match takes over its
 * place; if boards were removed, the ones below would jump up in the middle of a match.
 */
const slots = [];

function liveStatus(match) {
    if (match.reason) return resultText(match);
    if (match.turn === 0) return 'Nowy mecz';
    const missed = [];
    if (match.missedA) missed.push(`${match.botA} nie odpowiada: ${match.missedA}/5`);
    if (match.missedB) missed.push(`${match.botB} nie odpowiada: ${match.missedB}/5`);
    return [`Tura ${match.turn}`, ...missed].join(' · ');
}

function showLive(matches) {
    byId('no-matches').hidden = matches.length > 0;
    for (const slot of slots) {
        const running = matches.some(match => match.id === slot.match.id);
        if (!running && !slot.match.reason && !slot.free) {
            slot.board.show(slot.match, 'Mecz przerwany');
        }
        slot.free = !running;
    }
    for (const match of matches) {
        let slot = slots.find(taken => taken.match.id === match.id)
            ?? slots.find(taken => taken.free);
        if (!slot) {
            slot = { board: createBoard() };
            slots.push(slot);
            byId('live').append(slot.board.root);
        }
        slot.match = match;
        slot.free = false;
        slot.board.show(match, liveStatus(match), Boolean(match.reason));
    }
}

function connect() {
    const protocol = location.protocol === 'https:' ? 'wss:' : 'ws:';
    const socket = new WebSocket(`${protocol}//${location.host}/live`);
    socket.onopen = () => { byId('connection').textContent = ''; };
    socket.onmessage = event => showLive(JSON.parse(event.data).matches);
    socket.onclose = () => {
        byId('connection').textContent = '(łączę ponownie…)';
        setTimeout(connect, 2000);
    };
}

// --- Ranking and recent matches ---

async function getJson(path) {
    const response = await fetch(path);
    if (!response.ok) throw new Error(`${path}: ${response.status}`);
    return response.json();
}

function tableRow(...cells) {
    const row = element('tr');
    for (const cell of cells) {
        const column = element('td');
        column.append(cell);
        row.append(column);
    }
    return row;
}

/** Leaves unchanged tables alone, so a button does not vanish while it is being clicked. */
function fillTable(id, data, toRow) {
    const body = byId(id);
    const version = JSON.stringify(data);
    if (body.dataset.version === version) return;
    body.dataset.version = version;
    body.replaceChildren(...data.map(toRow));
}

async function refreshTables() {
    try {
        const [ranking, matches] = await Promise.all(
            [getJson('api/ranking'), getJson('api/matches')]);
        fillTable('ranking', ranking, (bot, index) => tableRow(
            index + 1, bot.name, Math.round(bot.rating), bot.wins, bot.draws, bot.losses));
        fillTable('matches', matches.slice(0, 10), matchRow);
    } catch (error) {
        console.warn('Could not refresh the tables', error);
    }
}

function matchRow(match) {
    const watch = element('button', '', 'Obejrzyj');
    watch.type = 'button';
    watch.addEventListener('click', () => openReplay(match.id));
    return tableRow(`${match.botA} – ${match.botB}`, `${match.scoreA}:${match.scoreB}`,
        REASONS[match.reason], watch);
}

// --- Replay ---

const replayBoard = createBoard();
const slider = byId('replay-turn');
const playButton = byId('replay-play');
let replay = null;
let playing = false;

async function openReplay(id) {
    try {
        replay = await getJson(`api/matches/${encodeURIComponent(id)}`);
    } catch (error) {
        console.warn('Could not load the replay', error);
        return;
    }
    slider.max = replay.frames.length - 1;
    slider.value = 0;
    setPlaying(true);
    showReplayTurn();
    byId('replay').hidden = false;
    byId('replay').scrollIntoView({ behavior: 'smooth' });
}

function showReplayTurn() {
    const turn = Number(slider.value);
    const last = replay.frames.length - 1;
    const status = turn === last ? resultText(replay.match) : `Tura ${turn} z ${last}`;
    replayBoard.show({ ...replay.match, ...replay.frames[turn] }, status, turn === last);
}

function setPlaying(value) {
    playing = value;
    playButton.textContent = playing ? 'Pauza' : 'Odtwórz';
}

playButton.addEventListener('click', () => {
    if (!playing && slider.value === slider.max) slider.value = 0;
    setPlaying(!playing);
});
slider.addEventListener('input', () => {
    setPlaying(false);
    showReplayTurn();
});
byId('replay-close').addEventListener('click', () => {
    setPlaying(false);
    byId('replay').hidden = true;
});
setInterval(() => {
    if (!playing) return;
    if (slider.value === slider.max) {
        setPlaying(false);
        return;
    }
    slider.value = Number(slider.value) + 1;
    showReplayTurn();
}, 60);

byId('replay-board').append(replayBoard.root);
connect();
refreshTables();
setInterval(refreshTables, 3000);
