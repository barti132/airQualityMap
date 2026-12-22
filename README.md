# Air Quality Map

Aplikacja webowa pokazująca na mapie aktualną jakość powietrza w Polsce, na podstawie danych z wielu niezależnych źródeł (stacje oficjalne i czujniki obywatelskie). Docelowo z alertami e-mail, gdy jakość powietrza w wybranym miejscu się pogorszy.

## Status

W budowie. Gotowe są: szkielet backendu (Spring Boot, SQLite z migracjami Flyway, obraz Dockera, Docker Compose), adapter GIOŚ, cykliczne pobieranie danych z zapisem do bazy, API stacji z indeksem EAQI oraz szkielet frontendu. Kolejne kroki: mapa we frontendzie, historia pomiarów, drugie źródło (Sensor.Community), alerty e-mail.

## Stack

- **Backend:** Java 21, Spring Boot, Maven (wrapper `mvnw`), SQLite + Flyway
- **Frontend:** Angular 22, TypeScript, testy w Vitest; mapa Leaflet w przygotowaniu
- **Uruchomienie:** Docker, Docker Compose
- **Docelowo:** AWS Lightsail, SES, Litestream (backup bazy do S3), GitHub Actions

## Struktura repozytorium

```
backend/              Spring Boot + Maven (Dockerfile w środku)
frontend/             Angular (interfejs)
docker-compose.yml    lokalne uruchomienie backendu
.env.example          szablon zmiennych dla Compose
```

## Uruchomienie lokalne

### Docker Compose

Wymagania: Docker z Docker Compose.

```bash
cp .env.example .env            # opcjonalnie; bez .env działają wartości domyślne
docker compose up --build
```

Backend odpowiada na `http://localhost:8080` (port zmienisz przez `BACKEND_PORT` w `.env`). Sprawdzenie, czy działa:

```bash
curl http://localhost:8080/actuator/health
```

Baza SQLite leży w nazwanym wolumenie `aqm-data` (w kontenerze `/data`), więc przeżywa restart i `docker compose down`. Usunięcie danych: `docker compose down -v`.

### Backend bez Dockera

Wymagania: JDK 21.

```bash
cd backend
mkdir -p data                   # katalog na plik bazy; sterownik SQLite go nie tworzy
SPRING_PROFILES_ACTIVE=local ./mvnw spring-boot:run
```

Na Windowsie w PowerShell: `$env:SPRING_PROFILES_ACTIVE="local"; .\mvnw.cmd spring-boot:run`.

Domyślna ścieżka bazy jest względna (`./data/air-quality.db`), więc aplikację trzeba uruchamiać z katalogu `backend/` (w IntelliJ: *Working directory* = `backend`). Inną ścieżkę ustawisz zmienną `AQM_DB_PATH`.

### Frontend

Wymagania: Node.js w linii `22.22.3+`, `24.15+` lub `26` oraz npm. Docker Compose nie uruchamia jeszcze frontendu.

```bash
cd frontend
npm ci
npm start
```

Interfejs jest pod `http://localhost:4200` (na razie strona z zaślepką mapy). Serwer deweloperski przekazuje zapytania `/api` do `http://localhost:8080` (plik `frontend/proxy.conf.json`), więc backend musi działać osobno, a CORS nie jest potrzebny.

Build produkcyjny: `npm run build`, wynik w `frontend/dist/frontend/browser`.

## Pobieranie danych

Backend pobiera aktualne pomiary ze stacji GIOŚ (PM2.5, PM10, NO2, O3, SO2) 5 sekund po starcie, a potem co 30 minut (odstęp liczony od końca poprzedniego cyklu). Przed zapisem odrzuca oczywiste błędy: wartości ujemne lub nierealnie duże oraz stacje o współrzędnych poza Polską. Całość trafia do bazy w jednej transakcji. Gdy źródło jest niedostępne albo zwróci pustą listę, w bazie zostają poprzednie dane.

**Uwaga:** po starcie aplikacja łączy się z publicznym API `api.gios.gov.pl`, także przy `docker compose up`. Pierwszy cykl to ok. 1200 zapytań i trwa ok. 2,3 minuty (w pomiarze: 289 stacji, 3644 odczyty). Harmonogram wyłączysz zmienną `AQM_INGEST_SCHEDULER_ENABLED=false`.

Część stacji nie ma bieżących wyników, bo mierzą tylko ręcznie (wyniki dochodzą po tygodniach). Takie stacje są zapisane bez pomiarów (w pomiarze: 80 z 289).

## API

`GET /api/stations?bbox=minLon,minLat,maxLon,maxLat[&source=gios]` zwraca aktywne stacje w obszarze (brzegi włącznie) z aktualnymi pomiarami i poziomem europejskiego indeksu EAQI.

| Parametr | Opis |
|---|---|
| `bbox` | wymagany; cztery liczby dziesiętne rozdzielone przecinkami, np. `14,49,24.3,55` |
| `source` | opcjonalny identyfikator źródła (litery, cyfry, `_`, `-`; do 50 znaków), np. `gios`; bez niego wszystkie źródła |

```bash
curl "http://localhost:8080/api/stations?bbox=19.8,49.9,20.2,50.2"
```

```json
[
  {
    "id": 1,
    "sourceId": "gios",
    "sourceType": "REFERENCE",
    "name": "Kraków, ul. Bujaka",
    "lat": 50.01,
    "lon": 19.95,
    "level": "FAIR",
    "complete": true,
    "readings": [
      {"parameter": "PM10", "value": 21.5, "unit": "µg/m³", "measuredAt": "2026-12-19T22:00:00Z", "level": "FAIR"}
    ]
  }
]
```

- `level` to najgorszy poziom z aktualnych pomiarów (`GOOD`, `FAIR`, `MODERATE`, `POOR`, `VERY_POOR`, `EXTREMELY_POOR`) albo `null`, gdy stacja nie ma aktualnych pomiarów. Kolory poziomów dobiera frontend.
- Pomiar starszy niż `aqm.index.max-reading-age` (domyślnie 3 godziny) jest pomijany, więc stacja bez świeżych danych ma pustą listę `readings`.
- `complete` mówi, czy stacja ma parametry wystarczające do pełnego indeksu (PM2.5 lub PM10 oraz NO2).
- `measuredAt` jest w UTC (ISO-8601); w bazie czasy to epoch seconds.
- Błędy mają format `application/problem+json` (RFC 9457), np. `400` dla niepoprawnego `bbox`.

### Dokumentacja OpenAPI

Specyfikacja OpenAPI 3.1 jest pod `GET /v3/api-docs`, a interaktywna dokumentacja (Swagger UI) pod `/swagger-ui/index.html`. Z tej specyfikacji frontend generuje klienta API. Na produkcji (profil `prod`) Swagger UI jest wyłączony, a specyfikacja zostaje.

## Testy

Backend:

```bash
cd backend
./mvnw verify
```

Testy integracyjne używają tymczasowego pliku SQLite, więc nie wymagają Dockera ani osobnej bazy i nie dotykają bazy deweloperskiej. Zewnętrzne API jest w testach zastępowane serwerem WireMock, więc testy nie łączą się z siecią.

Frontend:

```bash
cd frontend
npm run test:ci             # jednorazowo; `npm test` zostaje w trybie obserwowania
npx prettier --check .      # formatowanie
```

## Konfiguracja

Konfiguracja przez zmienne środowiskowe. Sekretów nie umieszczamy w repozytorium ani w obrazach.

| Zmienna | Gdzie | Domyślnie | Opis |
|---|---|---|---|
| `SPRING_PROFILES_ACTIVE` | Compose, backend | `prod` (Compose) | Profil Springa: `local` (logi DEBUG) lub `prod` |
| `BACKEND_PORT` | Compose | `8080` | Port backendu na hoście |
| `BACKEND_MEM_LIMIT` | Compose | `512m` | Limit pamięci kontenera; sterta JVM to 75% tej wartości |
| `AQM_DB_PATH` | backend | `./data/air-quality.db` (w obrazie `/data/air-quality.db`) | Ścieżka do pliku SQLite |
| `AQM_INGEST_SCHEDULER_ENABLED` | Compose, backend | `true` | Czy backend sam pobiera dane; `false` wyłącza cykl |
| `AQM_INGEST_INTERVAL` | backend | `PT30M` | Odstęp między cyklami (ISO-8601) |
| `AQM_INGEST_INITIAL_DELAY` | backend | `PT5S` | Opóźnienie pierwszego cyklu po starcie |
| `AQM_SOURCES_GIOS_ENABLED` | backend | `true` | Czy pobierać dane z GIOŚ |

Compose przekazuje do kontenera tylko zmienne z tabeli oznaczone `Compose`; pozostałe działają przy uruchomieniu bez Dockera albo po dopisaniu ich do sekcji `environment` w `docker-compose.yml`.

### Pozostałe właściwości

Każdą właściwość z `application.yaml` można nadpisać zmienną środowiskową: kropki zamieniamy na `_`, myślniki usuwamy, litery wielkie (np. `aqm.sources.gios.read-timeout` to `AQM_SOURCES_GIOS_READTIMEOUT`).

| Właściwość | Domyślnie | Opis |
|---|---|---|
| `aqm.sources.gios.base-url` | `https://api.gios.gov.pl/pjp-api/v1/rest` | Adres API GIOŚ |
| `aqm.sources.gios.connect-timeout` / `read-timeout` | `5s` / `15s` | Limity czasu połączenia i odpowiedzi |
| `aqm.sources.gios.concurrency` | `4` | Liczba równoległych zapytań o pomiary |
| `aqm.sources.gios.station-page-size` | `1000` | Rozmiar strony listy stacji |
| `aqm.sources.gios.readings-per-sensor` | `6` | Ile ostatnich godzin pobierać na stanowisko w cyklu |
| `aqm.sources.gios.sensor-cache-ttl` | `24h` | Jak długo trzymać w pamięci listę stanowisk stacji oraz to, które stanowiska są manualne (o nie nie pytamy w każdym cyklu) |
| `aqm.sources.gios.retry.max-retries` / `initial-delay` / `multiplier` | `3` / `500ms` / `2.0` | Ponawianie nieudanych zapytań (błędy sieci, 5xx, 429) |
| `aqm.ingest.bounds.min-lat` / `max-lat` | `48.9` / `55.0` | Dozwolony zakres szerokości geograficznej stacji |
| `aqm.ingest.bounds.min-lon` / `max-lon` | `14.0` / `24.3` | Dozwolony zakres długości geograficznej stacji |
| `aqm.ingest.max-values.<parametr>` | PM25 1000, PM10 2000, NO2 1000, O3 1000, SO2 2000 | Górny próg stężenia w µg/m³; większe odczyty są odrzucane |
| `aqm.index.max-reading-age` | `3h` | Pomiary starsze niż to są pomijane w odpowiedzi API i w indeksie |
| `aqm.index.thresholds.<parametr>` | tabela EAQI w `application.yaml` | Pięć górnych granic pasm w µg/m³ na parametr (ETC HE Report 2024/17, tabela 5.2); brak lub błąd wywala start |

## Baza danych

SQLite w trybie WAL (jeden proces zapisujący), schemat zarządzany migracjami Flyway w `backend/src/main/resources/db/migration`. Czasy są przechowywane jako epoch seconds w UTC.

## Źródła danych

Dane o jakości powietrza pochodzą z publicznego API Głównego Inspektoratu Ochrony Środowiska (GIOŚ), `api.gios.gov.pl`. Regulamin portalu wymaga wskazania źródła danych, więc interfejs pokaże je przy każdej stacji.
