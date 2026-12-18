# User Service

Microserviciul care administreaza profilurile utilizatorilor din Energy Management System. Pastreaza numele, username-ul, emailul si rolul, oferind operatii pentru administrator si pentru editarea profilului propriu.

Credentialele sunt administrate separat de [auth-service](https://gitlab.com/ds2026_30644_breban_vasile/ds2026_30644_breban_vasile_authservice), iar dispozitivele de [device-service](https://gitlab.com/ds2026_30644_breban_vasile/ds2026_30644_breban_vasile_deviceservice). Schimbarile profilurilor sunt publicate prin `sync-rabbitmq` catre device-service.

## Tehnologii si organizare

Java 21, Spring Boot 4.1.1, Maven Wrapper, Spring Security Resource Server, Spring Data JPA, PostgreSQL 17, Flyway, RabbitMQ, MapStruct, Lombok, OpenAPI/Swagger si Actuator.

Codul se afla in `src/main/java/ro/utcn/ds/userservice`:

| Pachet | Responsabilitate |
| --- | --- |
| `api`, `controller` | Contract REST si preluarea cererilor |
| `service`, `service/impl` | Operatii asupra profilurilor si regulile de business |
| `validation` | Validare, paginare si reguli pentru campurile utilizatorului |
| `repository` | Acces JPA si specificatii pentru cautare |
| `domain` | Entitatea User si rolurile ADMIN/CLIENT |
| `dto`, `mapper` | Cereri, raspunsuri si mapare |
| `security`, `config` | JWT, autorizare, CSRF si CORS |
| `exception`, `aspect` | Tratarea erorilor si jurnalizare |

Migrarile sunt in `src/main/resources/db/migration`, iar testele in `src/test`.

### Sincronizarea utilizatorilor

Migrarea V3 creeaza un outbox tranzactional. Crearea, actualizarea si stergerea unui utilizator produc `USER_CREATED`, `USER_UPDATED`, respectiv `USER_DELETED`. Mesajele contin numai `eventId`, `eventType` si `userId`, fara date personale, si sunt publicate pe `sync.events` cu routing key `user.changed`. Evenimentele pentru profilurile existente sunt create la migrare. La cererea `user.snapshot.request` a device-service, user-service pune din nou in outbox lista curenta; astfel se poate reface proiectia dupa o repornire.

## Model si reguli

Tabela `users` contine `id` UUID, `username`, `first_name`, `last_name`, `email`, `role`, `created_at` si `updated_at`.

- Username-ul si emailul sunt unice.
- Username-ul are intre 3 si 50 de caractere; prenumele si numele au maximum 100, emailul maximum 255.
- Rolurile profilurilor sunt `ADMIN` si `CLIENT`.
- Editarea profilului propriu permite schimbarea username-ului, prenumelui, numelui si emailului. ID-ul si rolul nu se modifica prin aceasta operatie.
- Actualizarile proprii si cele administrative blocheaza aceeasi inregistrare pentru a evita suprascrierea concurenta a rolului.

Profilul nu contine parola. `POST /api/users` creeaza numai profilul; pentru un cont complet din admin se foloseste `POST /api/auth/admin/users`.

Migrarile includ opt profiluri demonstrative: doi administratori si sase clienti. Ele nu creeaza credentiale in auth-service. Migrarea de seed contine `TRUNCATE` si este destinata aplicarii initiale prin Flyway; nu trebuie rulata manual peste datele curente.

## API si autorizare

Prefix: `/api/users`. Pentru forma exacta a DTO-urilor consultati Swagger.

| Metoda si ruta | Acces | Comportament |
| --- | --- | --- |
| `GET /api/users` | ADMIN | Lista paginata, sortata si filtrata |
| `POST /api/users` | ADMIN sau SERVICE | Creeaza profil; SERVICE poate crea doar CLIENT; `201` |
| `GET /api/users/me` | ADMIN, CLIENT | Profilul identificat din JWT |
| `PUT /api/users/me` | ADMIN, CLIENT | Editeaza cele patru campuri ale profilului propriu |
| `GET /api/users/{id}` | ADMIN, SERVICE sau proprietarul profilului | Detalii profil |
| `PUT /api/users/{id}` | ADMIN | Editeaza profilul, inclusiv rolul |
| `DELETE /api/users/{id}` | SERVICE | Cleanup intern idempotent; `204`, inclusiv daca profilul lipseste |
| `GET /api/users/by-username?username=...` | SERVICE | Cautare exacta folosita intern la autentificare |
| `GET /api/users/by-email?email=...` | SERVICE | Cautare exacta folosita intern pentru identitatea Google |

SERVICE este o autoritate tehnica pentru comunicarea cu auth-service, nu un rol disponibil utilizatorilor.

### Cautare si paginare

Exemplu pentru administrator:

```http
GET /api/users?page=0&size=20&sort=firstName,asc&search=ana
```

- `page` porneste de la 0; `size` este intre 1 si 100, implicit 20.
- Sortarea accepta `username`, `firstName`, `lastName`, `email`, `role`; implicit username.
- `search` este optional, maximum 100 de caractere dupa eliminarea spatiilor de la margini.
- Cautarea ignora diferentele de litere mari/mici si verifica username, prenume, nume, numele complet si emailul.
- Filtrarea se aplica in baza de date inainte de paginare. Caracterele `%` si `_` sunt tratate literal.
- Raspunsul include lista `content` si metadate de paginare, inclusiv numarul total de rezultate.

### Securitate si integrare

Serviciul valideaza JWT-ul, emitentul, expirarea si autoritatea necesara. Browserul foloseste cookie-ul `access_token` si protectie CSRF la modificari; apelurile cu Bearer token folosesc autorizarea din header.

Auth-service apeleaza acest serviciu pentru inregistrare, login, citirea profilului si verificarea rolului actual la gateway. Device-service primeste evenimentele profilurilor prin RabbitMQ; daca profilul nu este inca sincronizat, verifica existenta prin HTTP, transmitand token-ul administratorului.

Stergerea completa este coordonata de auth-service: blocheaza contul, dezasociaza dispozitivele, apoi apeleaza stergerea idempotenta a profilului si elimina credentialele. Endpoint-ul local de stergere accepta numai SERVICE; administratorul foloseste `DELETE /api/auth/admin/users/{id}`. Un profil deja absent produce tot `204`, pentru reluarea sigura a cleanup-ului. Bazele nu sunt legate prin chei straine intre servicii. Un JWT vechi poate ramane valid la verificarea directa pana la expirare; gateway-ul verifica si starea curenta a contului.

## Configurare si pornire

Pornirea intregului sistem este descrisa in [README-ul general](https://gitlab.com/ds2026_30644_breban_vasile/ds2026_30644_breban_vasile_assignment1). Din `reverse-proxy`:

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\scripts\start.ps1
```

Creati `.env` din `.env.example` doar la prima configurare si completati valorile lipsa:

| Variabile | Utilizare |
| --- | --- |
| `POSTGRES_DB`, `POSTGRES_USER`, `POSTGRES_PASSWORD` | Initializarea PostgreSQL |
| `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` | Conectarea aplicatiei la baza |
| `DB_PORT`, `APP_PORT`, `SERVER_PORT` | Port publicat baza, port publicat serviciu si port intern |
| `USER_DB_VOLUME` | Volum extern persistent; exemplu `user-db-data` |
| `JWT_SECRET`, `JWT_ISSUER` | Identice cu valorile din celelalte trei servicii backend |
| `COOKIE_SECURE`, `CORS_ALLOWED_ORIGINS` | Cookie-uri si origini permise |
| `SPRING_PROFILES_ACTIVE`, `APP_LOG_LEVEL`, `JAVA_TOOL_OPTIONS` | Profil (`dev,messaging` in Docker), loguri si optiuni JVM |
| `SYNC_RABBITMQ_HOST`, `SYNC_RABBITMQ_PORT`, `RABBITMQ_USERNAME`, `RABBITMQ_PASSWORD` | Brokerul de sincronizare, cu aceleasi credentiale ca in `messaging/.env` |

`POSTGRES_USER` trebuie sa corespunda lui `DB_USERNAME`, iar `POSTGRES_PASSWORD` lui `DB_PASSWORD`. In Docker, `DB_URL` foloseste `user-db:5432`, nu `localhost`.

Compose-ul propriu defineste user-service si user-db, dar user-service depinde si de `sync-rabbitmq` definit in `messaging/compose.yaml`. Porniti-l prin Compose-ul principal din `reverse-proxy`, care include brokerul. Reteaua `sd-proxy` si volumul extern sunt create de scriptul general daca lipsesc. Datele existente sunt pastrate prin reutilizarea volumului.

Pentru rulare din IDE configurati explicit variabilele si folositi PostgreSQL publicat pe `localhost:5434`. Cu profilul `messaging`, brokerul de sincronizare este pe `localhost:5673`. `.env` nu este importat automat de Spring Boot. Evitati pornirea simultana a unei instante IDE si a celei Docker pe acelasi port.

## Documentatie si testare

- [Swagger direct](http://localhost:8081/swagger-ui/index.html).
- [Swagger prin gateway](http://users.localhost:8000/swagger-ui/index.html).
- [OpenAPI](http://localhost:8081/v3/api-docs).
- [Health](http://localhost:8081/actuator/health).
- Teste: `./mvnw test` sau `.\mvnw.cmd test`, cu Java 21 si Docker pornit pentru Testcontainers.

Testele verifica logica serviciului, integrarea cu PostgreSQL, validarea, cautarea/paginarea si autorizarea. Build-ul Docker omite testele, deci verificarea se executa separat. Pentru scenarii complete folositi [planul de testare](https://gitlab.com/ds2026_30644_breban_vasile/ds2026_30644_breban_vasile_reverseproxy/-/blob/main/docs/PLAN-TESTARE.md).

Erori relevante: `400` pentru validare sau parametri invalizi, `401` pentru autentificare lipsa/invalida, `403` pentru acces interzis sau CSRF, `404` pentru profil inexistent si `409` pentru username/email duplicat.
