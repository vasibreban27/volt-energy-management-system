# Auth Service

Microserviciul de autentificare al aplicatiei Energy Management System. Gestioneaza conturile locale, autentificarea cu Google, emiterea sesiunilor si verificarea accesului prin gateway.

Profilurile sunt administrate de `user-service`. Auth-service pastreaza credentialele si sesiunile, folosind ID-ul profilului pentru legatura dintre cele doua baze de date.

## Tehnologii si organizare

Java 21, Spring Boot 4.1.1, Maven Wrapper, Spring Security, OAuth2/OIDC, JWT HS256, Spring Data JPA, PostgreSQL 17, Flyway, BCrypt, MapStruct, Lombok, OpenAPI/Swagger si Actuator.

Codul aplicatiei se afla in `src/main/java/ro/utcn/ds/authservice`:

| Pachet | Responsabilitate |
| --- | --- |
| `api`, `controller` | Contractele HTTP si preluarea cererilor |
| `service`, `service/impl` | Inregistrare, login, refresh si autentificare Google |
| `security`, `config` | Validarea JWT, CSRF, Google si autorizarea gateway-ului |
| `client` | Apeluri HTTP catre user-service |
| `domain`, `repository` | Conturi si refresh token-uri persistate |
| `dto`, `mapper` | Date de intrare/iesire si transformari |
| `helper` | Operatii comune pentru autentificare si cookie-uri |
| `exception`, `aspect` | Raspunsuri de eroare si jurnalizare |

Migrarile SQL sunt in `src/main/resources/db/migration`, iar testele in `src/test`.

## Model de date

| Tabela | Date principale |
| --- | --- |
| `auth_accounts` | ID cont, `user_id` unic, `password_hash`, `google_subject`, `enabled`, timestamp-uri |
| `account_deletions` | UUID profil, etapa, incercari, urmatoarea executie si finalizare |
| `refresh_tokens` | Cont, hash token, familie de token-uri, expirare, revocare si creare |

`user_id` identifica profilul din user-service. Nu exista cheie straina intre bazele microserviciilor. Un cont are cel putin o metoda de autentificare: parola locala sau identitate Google. Refresh token-urile apartin contului printr-o cheie straina locala.

Parolele locale sunt salvate cu BCrypt, cost 12. Refresh token-urile sunt aleatoare, iar in baza se salveaza doar hash-ul SHA-256. Subiectul JWT este UUID-ul profilului; schimbarea username-ului nu schimba identitatea contului.

## API

Prefix: `/api/auth`. Structura completa a cererilor si raspunsurilor este disponibila in Swagger.

| Metoda si ruta | Acces | Rezultat |
| --- | --- | --- |
| `GET /csrf` | Public | Token CSRF si cookie pentru cererile care modifica date |
| `POST /register` | Public | Creeaza profil CLIENT si credentiale locale; `201` |
| `POST /login` | Public | Verifica username/parola si seteaza cookie-urile sesiunii |
| `POST /refresh` | Refresh token valid | Roteaza refresh token-ul si emite un access token nou |
| `POST /logout` | Operatie idempotenta | Revoca familia refresh token-ului si sterge cookie-urile; `204` |
| `POST /logout-all` | Autentificat | Revoca toate familiile refresh ale contului; `204` |
| `GET /me` | Autentificat | Returneaza profilul curent |
| `POST /admin/users` | ADMIN | Creeaza cont complet, cu profil, rol si parola; `201` |

`POST /register` primeste `username`, `firstName`, `lastName`, `email`, `password`. Inregistrarea publica nu permite alegerea rolului ADMIN si nu autentifica automat utilizatorul. Endpoint-ul de administrare primeste suplimentar `role` si pastreaza sesiunea administratorului care a creat contul.

`GET /api/auth/authorize` este endpoint-ul intern folosit de Traefik ForwardAuth. Nu este expus prin gateway si nu reprezinta un flux de autentificare pentru utilizator.

## Fluxul unui cont local

1. Auth-service valideaza cererea si hash-uieste parola.
2. Creeaza profilul in user-service. Inregistrarea publica foloseste un JWT intern scurt, cu autoritate SERVICE, limitata la crearea unui CLIENT. Crearea din admin transmite autorizarea administratorului.
3. Salveaza credentialele asociate ID-ului primit.
4. Daca salvarea credentialelor esueaza, incearca stergerea compensatorie a profilului. Operatia implica doua baze si nu este o tranzactie distribuita; o compensare esuata este jurnalizata.
5. La login, cauta profilul dupa username, verifica BCrypt si emite sesiunea.

Un profil introdus numai in baza user-service nu poate fi folosit pentru login local pana nu are credentiale in auth-service.

## Sesiuni, cookie-uri si CSRF

| Cookie | HttpOnly | Path | Scop |
| --- | --- | --- | --- |
| `access_token` | Da | `/` | JWT pentru acces la API |
| `refresh_token` | Da | `/api/auth` | Reinnoirea sesiunii |
| `XSRF-TOKEN` | Nu | `/` | Protectie CSRF; valoarea este trimisa in header |

Cookie-urile folosesc `SameSite=Lax`. `Secure` este controlat prin `COOKIE_SECURE`: `false` pentru HTTP local, `true` pentru o instalare HTTPS. Token-urile de autentificare nu sunt returnate in JSON si nu sunt pastrate in localStorage de frontend.

Pentru cererile POST, inclusiv login/register, clientul obtine mai intai token-ul de la `GET /api/auth/csrf` si trimite header-ul `X-XSRF-TOKEN`. Frontend-ul implementeaza automat acest flux.

Refresh-ul foloseste rotatie si detectia reutilizarii: prezentarea unui refresh token revocat poate revoca intreaga familie. Logout-ul revoca refresh token-uri; un access JWT deja emis poate ramane valid la validarea directa pana la expirare. Duratele sunt configurabile, exemplele folosind 15 minute pentru access si 7 zile pentru refresh.

La ForwardAuth se verifica si starea actuala a contului, profilului si rolului. Gateway-ul poate respinge un cont dezactivat, un profil sters sau un rol modificat fara a se baza exclusiv pe rolul vechi din JWT.

## Stergerea completa a unui cont

Administratorul foloseste `DELETE /api/auth/admin/users/{userId}`. Endpoint-ul raspunde `202` dupa salvarea cererii si blocarea contului, fara a astepta disponibilitatea tuturor dependentelor. Daca operatia pentru acel UUID este deja finalizata, raspunde `200`. Un UUID deja absent este tratat idempotent.

Auth-service salveaza progresul in `account_deletions` si revoca refresh token-urile in aceeasi tranzactie cu dezactivarea contului. Worker-ul parcurge etapele:

1. `DEVICES`: cere device-service sa dezasocieze toate dispozitivele; dispozitivele sunt pastrate.
2. `PROFILE`: sterge profilul prin endpoint-ul intern autorizat din user-service.
3. `CREDENTIALS`: elimina contul local/Google si toate refresh token-urile asociate.
4. `COMPLETED`: marcheaza finalizarea si pastreaza numai metadatele tehnice ale operatiei.

La eroare se salveaza etapa curenta, numarul de incercari si urmatoarea executie. Reincercarile pornesc implicit dupa 10 secunde si cresc exponential pana la maximum 5 minute, fara abandon automat. Worker-ul verifica operatiile la 5 secunde, reia progresul dupa restart si poate rula in mai multe instante prin blocare PostgreSQL `SKIP LOCKED`.

Apelurile interne folosesc token-uri SERVICE noi, nu sesiunea administratorului. Operatiile sunt idempotente: o cerere sau un pas poate fi repetat dupa pierderea unui raspuns. Nu exista o tranzactie atomica intre cele trei baze. Erorile de configurare/autorizare necesita corectare operationala; operatia ramane vizibila pentru reincercare.

Device-service retine UUID-ul proprietarului sters in `device_owners` si serializeaza cleanup-ul cu asocierile noi. Astfel, o asociere concurenta nu poate lasa dispozitive legate de profilul sters. In auth-service, crearea credentialelor si cererea de stergere folosesc aceeasi blocare tranzactionala pentru UUID, inclusiv cand randul contului nu exista inca.

Progresul este disponibil administratorului prin `GET /api/auth/admin/users/{userId}/deletion`, iar lista operatiilor active prin `GET /api/auth/admin/user-deletions`. Frontend-ul afiseaza stergerile in curs si actualizeaza lista automat. Stergerea propriului cont inchide sesiunea, iar worker-ul continua independent.

Stergerea directa `DELETE /api/users/{id}` este rezervata autoritatii SERVICE si este refuzata administratorilor, inclusiv prin gateway. Endpoint-ul device-service `DELETE /internal/users/{userId}/devices` accepta numai SERVICE si nu este rutat public. Datele personale/credentialele sunt eliminate; raman UUID-uri si metadate de progres pentru siguranta reincercarilor.

## Autentificare Google

Activarea necesita `SPRING_PROFILES_ACTIVE=dev,google`, `GOOGLE_CLIENT_ID` si `GOOGLE_CLIENT_SECRET` in `.env`.

- Pornire din browser: `http://localhost:8083/oauth2/authorization/google?flow=web`.
- Callback de configurat in Google Cloud: `http://localhost:8083/login/oauth2/code/google`.
- Dupa succes, browserul revine la `http://localhost:8000/auth/google/callback`, folosind `FRONTEND_BASE_URL`.
- Identitatea este legata de `google_subject`, nu de username-ul editabil.
- Un cont Google nou primeste profil CLIENT si nu are implicit parola locala.
- Daca emailul apartine deja unui cont local, aplicatia nu leaga automat cele doua identitati.

Parola Google nu este transmisa aplicatiei si nu functioneaza in formularul local. Nu sunt implementate asocierea manuala Google/local, setarea unei parole pentru un cont exclusiv Google sau recuperarea parolei.

## Configurare si pornire

Pornirea recomandata este cea a intregii aplicatii, descrisa in [README-ul general](https://gitlab.com/ds2026_30644_breban_vasile/ds2026_30644_breban_vasile_assignment1). Din `reverse-proxy`:

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\scripts\start.ps1
```

La prima configurare, copiati `.env.example` in `.env` doar daca fisierul nu exista si completati:

| Variabile | Utilizare |
| --- | --- |
| `DB_NAME`, `DB_USERNAME`, `DB_PASSWORD`, `DB_URL` | PostgreSQL; in Docker URL-ul foloseste `auth-db:5432` |
| `AUTH_DB_HOST_PORT`, `AUTH_APP_PORT`, `SERVER_PORT` | Porturi publicate si portul aplicatiei |
| `AUTH_DB_VOLUME` | Volum extern persistent; exemplu `sd-auth-db-data` |
| `JWT_SECRET`, `JWT_ISSUER` | Aceleasi valori in toate cele patru servicii backend; secret Base64 de minimum 32 bytes |
| `JWT_ACCESS_TOKEN_TTL`, `JWT_REFRESH_TOKEN_TTL` | Durata token-urilor |
| `USER_SERVICE_BASE_URL`, `DEVICE_SERVICE_BASE_URL` | Adrese interne pentru profil si cleanup dispozitive |
| `ACCOUNT_DELETION_POLL_INTERVAL`, `ACCOUNT_DELETION_RETRY_DELAY`, `ACCOUNT_DELETION_MAX_RETRY_DELAY` | Interval worker si backoff; exemple 5s, 10s, 5m |
| `COOKIE_SECURE`, `CORS_ALLOWED_ORIGINS` | Politica cookie-urilor si originile frontend acceptate |
| `SPRING_PROFILES_ACTIVE`, `APP_ENVIRONMENT` | Profilul si mediul aplicatiei |
| `FRONTEND_BASE_URL`, `GOOGLE_CLIENT_ID`, `GOOGLE_CLIENT_SECRET` | Redirect frontend si configurare Google optionala |
| `JAVA_TOOL_OPTIONS` | Optiuni JVM, inclusiv heap pentru Docker |

`.env` este citit de Docker Compose. Pentru rulare din IDE, configurati explicit variabilele, `DB_URL` cu `localhost:5436` si `USER_SERVICE_BASE_URL=http://localhost:8081`. Spring Boot nu importa automat `.env`.

Compose-ul propriu porneste serviciul si baza sa, dar autentificarea necesita user-service, reteaua externa `sd-proxy` si volumul extern configurat. Scriptul general pregateste resursele lipsa.

Pentru instalarea izolata pe un VM Azure si jobul GitLab `deploy-azure`, urmeaza [ghidul de deploy](deploy/azure/README.md). Acesta porneste auth-service si PostgreSQL cu portul aplicatiei legat numai de loopback pe VM; pentru fluxul complet de autentificare sunt necesare si celelalte servicii.

## Documentatie si verificare

- [Swagger](http://localhost:8083/swagger-ui/index.html).
- [OpenAPI](http://localhost:8083/v3/api-docs).
- [Health](http://localhost:8083/actuator/health).
- Teste backend: `./mvnw test` sau `.\mvnw.cmd test` pe Windows, cu Java 21 si Docker pentru Testcontainers.
- Testare integrata: [instructiunile Docker](https://gitlab.com/ds2026_30644_breban_vasile/ds2026_30644_breban_vasile_reverseproxy/-/blob/main/README.md#testare).

Testele acopera logica de autentificare, integrarea HTTP, persistenta si securitatea. Build-ul imaginii Docker omite testele; acestea se ruleaza separat.

Erori relevante: `400` pentru cereri invalide, `401` pentru credentiale/sesiune invalida, `403` pentru acces sau CSRF, `409` pentru username/email duplicat, `503` pentru indisponibilitatea user-service si `504` pentru timeout. Conflictele de profil sunt propagate ca atare, fara a fi transformate generic in indisponibilitate.
