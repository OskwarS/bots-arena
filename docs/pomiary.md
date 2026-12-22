# Pomiary wydajności

**Pytanie:** ile meczów naraz prowadzi serwer, zanim tury przestaną mieścić się w limicie 100 ms?

**Jak mierzę** ([LoadTest.java](../src/main/java/botsarena/bench/LoadTest.java)): zwykłe zasady (100 ms na turę, 100 ms przerwy, 200 tur),
prawdziwe połączenia WebSocket i zapis do SQLite. Boty działają w osobnym procesie, odpowiadają od razu i nigdy nie wybierają `STAY`,
więc każde `STAY` w wyniku to tura stracona przez przeciążenie. Każdy pomiar trwał 32 s od podłączenia wszystkich botów.

**Sprzęt:** Ryzen 5 5600X (6 rdzeni, 12 wątków), 16 GB RAM, Windows 10, Java 21. Serwer i boty na tym samym komputerze.

| Meczów naraz | Botów | Stracone ruchy | Czas tury: mediana | p99 | Maks. | Procesor | Szczyt zwykłych wątków |
|---|---|---|---|---|---|---|---|
| 1000 | 2000 | 0 z 400 000 | 9 ms | 20 ms | 57 ms | 1,4 rdzenia | 275 |
| 2000 | 4000 | 24 z 800 000 (0,003%) | 11 ms | 37 ms | 115 ms | 1,8 rdzenia | 275 |
| 4000 | 8000 | 1494 z 1 600 000 (0,093%) | 19 ms | 100 ms | 811 ms | 4,1 rdzenia | 275 |

Czas tury podany jest bez celowej przerwy 100 ms. Znaczną część mediany stanowi prawdopodobnie niedokładność `Thread.sleep` w Windows.

**Ograniczenia:** jedno uruchomienie na poziom, brak prawdziwej sieci, jeden komputer. Mówi to o rzędzie wielkości, nie o wydajności produkcyjnej.

## Wąskie gardło znalezione dzięki pomiarowi

Przy 1000 meczów pojedyncze tury trwały nawet ponad sekundę, choć procesor był prawie bezczynny.
Flight Recorder pokazał 913 czekań na blokadę `synchronized` w klasie zapisującej do bazy.

W Javie 21 wątek wirtualny czekający na `synchronized` nie zwalnia wątku systemowego, na którym działa. Tych jest tyle, ile rdzeni procesora,
więc kilkanaście meczów czekających na zapis zatrzymywało wszystkie pozostałe. `ReentrantLock` nie ma tego problemu.

| 1000 meczów | p99 | p99,9 | Maks. |
|---|---|---|---|
| `synchronized` | 291 ms | 771 ms | 1060 ms |
| `ReentrantLock` | 19 ms | 26 ms | 67 ms |

Java 24 usunęła to ograniczenie `synchronized` (JEP 491).

## Jak powtórzyć

```
./mvnw package
java -cp target/bots-arena.jar botsarena.bench.LoadTest 1000 32
```
