# Protokół botów

Bot łączy się przez WebSocket z adresem `/bot`. Wszystkie wiadomości to JSON wysyłany jako tekst, najwyżej 4 KB od bota.

## 1. Powitanie

Bot musi zacząć od przedstawienia się:

```json
{"type": "hello", "name": "greedy", "key": "klucz-dostępu"}
```

Nazwa: 1–20 znaków spośród liter `a-z A-Z`, cyfr, `_` i `-`. Serwer odpowiada `{"type": "welcome", "name": "greedy"}`
albo wysyła `{"type": "error", "message": "..."}` i zamyka połączenie (zły klucz, zajęta nazwa, niezrozumiała wiadomość).

## 2. Tura

```json
{
  "type": "turn", "matchId": "5f0c...", "turn": 7, "timeLimitMs": 100, "you": "A",
  "positionA": {"x": 3, "y": 4}, "positionB": {"x": 15, "y": 12},
  "rows": ["AAA.................", "..."]
}
```

`rows` to plansza od góry do dołu: `A` i `B` to zajęte pola, `.` to wolne. Pole (0, 0) jest w lewym górnym rogu.

Odpowiedź musi powtórzyć `matchId` i `turn`:

```json
{"type": "move", "matchId": "5f0c...", "turn": 7, "move": "RIGHT"}
```

Ruchy: `UP`, `DOWN`, `LEFT`, `RIGHT`, `STAY`.

- Liczy się pierwsza odpowiedź w turze.
- Odpowiedź na inną turę jest ignorowana.
- Brak odpowiedzi w terminie albo niepoprawna wiadomość: bot stoi, tura jest stracona.
- 5 straconych tur z rzędu albo rozłączenie: walkower.

## 3. Sprawdzanie, czy bot żyje

Co 10 sekund serwer wysyła `{"type": "ping"}`, także w trakcie meczu. Bot musi odpowiedzieć `{"type": "pong"}` przed następnym pingiem,
inaczej zostanie rozłączony.

## 4. Koniec meczu

```json
{"type": "end", "matchId": "5f0c...", "result": "WIN", "reason": "TURNS_PLAYED"}
```

`result`: `WIN`, `LOSS`, `DRAW`. `reason`: `TURNS_PLAYED`, `MISSED_TURNS`, `DISCONNECTED`.
