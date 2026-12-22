# BotsArena

Serwer w Javie 21, na którym programy (boty) grają przeciwko sobie w walkę o terytorium. Mecze można oglądać na żywo w przeglądarce, a zapisane odtworzyć ruch po ruchu.

Gra jest celowo prosta. Ciekawe jest to, co dzieje się pod spodem: limity czasu, boty, które się zawieszają, tysiąc meczów naraz i widzowie, którzy nie mogą ich spowolnić.

**[Zobacz demo na żywo](https://bots-arena.onrender.com)** (darmowy hosting: po przerwie pierwsze wejście może potrwać około minuty, a ranking zaczyna się od nowa)

![Dwa mecze na żywo, ranking i ostatnie mecze](docs/zrzut.png)

## Uruchomienie

Potrzebny jest tylko Docker:

```
docker compose up --build
```

Strona działa pod adresem <http://localhost:7070>. Pięć botów gra bez przerwy, a jeden z nich (`broken`) celowo się zawiesza, żeby było widać, jak serwer to znosi.

## Jak to działa

```mermaid
flowchart LR
    B1[Bot A] <-->|WebSocket, JSON| S
    B2[Bot B] <-->|WebSocket, JSON| S
    subgraph S[Serwer]
        M[Dobieranie par] --> R[Mecz: jeden wątek wirtualny]
        R --> E[Silnik gry]
        R -->|najnowszy stan| L[Transmisja]
        R -->|wynik i ruchy| D[(SQLite)]
    end
    L -->|WebSocket| W[Przeglądarki]
    D -->|HTTP| W
```

W każdej turze serwer wysyła obu botom planszę i czeka na ruchy najwyżej 100 ms. Oba boty ruszają się jednocześnie, a zajęte pole przechodzi na ich kolor. Po 200 turach wygrywa większe terytorium.

## Najważniejsze decyzje

| Problem | Rozwiązanie |
|---|---|
| Bot się zawiesił | Mecz czeka najwyżej do terminu tury. Brak ruchu oznacza postój, a 5 takich tur z rzędu walkower. |
| Odpowiedź przyszła za późno | Każda niesie numer meczu i tury, więc spóźniony ruch nie trafi do następnej tury. |
| Bot pożera pamięć lub procesor | Boty to osobne procesy; w Dockerze każdy ma własny kontener z limitami. |
| Wiele meczów naraz | Jeden wątek wirtualny na mecz. Tylko on zmienia planszę, więc nie potrzebuje ona blokad. |
| Wolna przeglądarka | Każdy widz ma własny wątek i krótką kolejkę, z której wypadają najstarsze klatki. Mecz nigdy na niego nie czeka. |
| Awaria w trakcie zapisu | Wynik meczu i ranking Elo zapisują się w jednej transakcji. |
| Powtórki | Gra jest deterministyczna, więc wystarczy zapisać ruchy (400 znaków na mecz), a silnik odtworzy resztę. |

## Wydajność

W teście na jednym komputerze (Ryzen 5 5600X) serwer prowadził **1000 meczów naraz (2000 botów) bez ani jednej straconej tury**, a przy 2000 meczów stracił 0,003% ruchów.

Pomiar ujawnił też prawdziwy błąd: zapis do bazy w `synchronized` blokował wątki, na których toczyły się inne mecze. Po zmianie na `ReentrantLock` najdłuższa tura skróciła się z 1060 do 67 ms. Metoda, wyniki i ograniczenia: [pomiary](docs/pomiary.md).

## Własny bot

Bot może powstać w dowolnym języku, który obsługuje WebSocket. Gotowy przykład w JavaScripcie, bez bibliotek, to [examples/bot.mjs](examples/bot.mjs) (Node.js 22 lub nowszy):

```
node examples/bot.mjs moj-bot
```

Wszystkie wiadomości opisuje [protokół](docs/protokol.md).

## Budowanie i testy

Potrzebna jest Java 21:

```
./mvnw package
```

Ponad 100 testów sprawdza między innymi boty, które milczą, spóźniają się, wysyłają bzdury i zrywają połączenie, a także zapis przerwany w połowie i równoległe dobieranie par.

## Czego tu nie ma

- **Kont użytkowników.** Boty mają wspólny klucz dostępu, bo wszystkie są moje.
- **Uruchamiania cudzego kodu.** Bezpieczna piaskownica to osobny, duży projekt.
- **Wielu serwerów.** Stan trwających meczów jest w pamięci, więc po awarii mecze w toku przepadają. Nie psują jednak rankingu.

## Technologie

Java 21, Javalin (Jetty), Jackson, SQLite, JUnit 5, Maven, Docker. Strona to zwykły HTML, CSS i JavaScript.
