# Device Service

Microserviciul care administreaza dispozitivele din Energy Management System si asocierea lor cu utilizatorii. Administratorul gestioneaza toate dispozitivele, iar clientul poate consulta si edita dispozitivele proprii.

Un dispozitiv are cel mult un proprietar. Un utilizator poate avea oricate dispozitive; asocierea unui dispozitiv nu elimina utilizatorul dintre optiunile pentru alte asocieri.

## Tehnologii si organizare

Java 21, Spring Boot 4.1.1, Maven Wrapper, Spring Security Resource Server, Spring Data JPA, PostgreSQL 17, Flyway, MapStruct, Lombok, OpenAPI/Swagger si Actuator.

Codul se afla in `src/main/java/ro/utcn/ds/deviceservice`:

| Pachet | Responsabilitate |
| --- | --- |
| `api`, `controller` | Contract REST si delegarea cererilor |
| `service`, `service/implementation` | CRUD, listare si asociere |
| `security` | Validarea accesului si verificarea proprietarului |
| `repository` | Persistenta si specificatii pentru filtrare |
| `client` | Verificarea utilizatorilor prin user-service |
| `domain` | Entitatea Device |
| `dto`, `mapper` | Cereri, raspunsuri si conversii |
| `config`, `exception`, `aspect` | Configurare, erori si jurnalizare |

Migrarile sunt in `src/main/resources/db/migration`, iar testele in `src/test`.

## Model si validare

Tabela `devices` contine:

| Camp | Semnificatie |
| --- | --- |
| `id` | UUID-ul dispozitivului |
| `name` | Nume obligatoriu, maximum 100 de caractere |
| `description` | Descriere optionala, maximum 1000 de caractere |
| `address` | Adresa optionala, maximum 255 de caractere |
| `max_consumption` | Prag de energie in kWh pentru o ora; valoare strict pozitiva, maximum 9 cifre intregi si 3 zecimale |
| `user_id` | UUID-ul proprietarului sau null pentru dispozitiv neasociat |
| `created_at`, `updated_at` | Date de audit |

`user_id` este indexat si nu este unic. Referinta catre profil este logica, fara cheie straina intre bazele serviciilor. La asociere, existenta profilului este verificata prin user-service.

Consumul maxim este un prag orar exprimat in kWh. Campul JSON ramane `maxConsumption`, iar unitatea este precizata in documentatia API si in interfata. Serviciul nu stocheaza masuratori sau serii de consum; comparatia cu pragul va fi implementata in monitoring-service.

Migrarile includ opt dispozitive demonstrative. Migrarea de seed contine `TRUNCATE` si se aplica initial prin Flyway; nu trebuie relansata manual peste date existente.

## API si permisiuni

Prefix: `/api/devices`. In Swagger sunt disponibile DTO-urile complete.

| Metoda si ruta | ADMIN | CLIENT |
| --- | --- | --- |
| `GET /api/devices` | Toate dispozitivele sau filtrare dupa proprietar | Numai dispozitivele proprii |
| `POST /api/devices` | Creeaza dispozitiv; `201` | Interzis |
| `GET /api/devices/{id}` | Orice dispozitiv | Numai dispozitiv propriu |
| `PUT /api/devices/{id}` | Editeaza orice dispozitiv | Editeaza numai dispozitiv propriu |
| `DELETE /api/devices/{id}` | Sterge dispozitiv; `204` | Interzis |
| `PUT /api/devices/{id}/user` | Asociaza sau schimba proprietarul | Interzis |
| `DELETE /api/devices/{id}/user` | Elimina asocierea, pastrand dispozitivul | Interzis |

Crearea si editarea folosesc `name`, `description`, `address`, `maxConsumption`. Asocierea este o operatie separata, cu body `{"userId":"UUID"}`. Editarea obisnuita nu modifica proprietarul. Asocierea si dezasocierea returneaza dispozitivul actualizat cu status `200`.

### Cautare, sortare si paginare

```http
GET /api/devices?page=0&size=20&sort=name,asc&search=pompa
GET /api/devices?userId=UUID&page=0&size=20
```

- Paginile incep de la 0, dimensiunea implicita este 20, iar configuratia limiteaza dimensiunea la 100.
- Sortarea implicita este dupa `name`, cu ID pentru ordonare stabila.
- Cautarea verifica nume, descriere si adresa, fara diferentiere intre litere mari/mici.
- `search` are maximum 100 de caractere dupa trim; `%` si `_` sunt cautate literal.
- Filtrarea dupa proprietar si cautarea se combina in baza de date, inainte de paginare.
- Raspunsul include `content` si metadatele paginii, inclusiv totalul rezultatelor.

Un client care cere lista pentru alt `userId` primeste `403`. Citirea sau editarea unui dispozitiv strain ori neasociat returneaza `404` pentru client. Regulile sunt aplicate in backend, inclusiv cand cererea este trimisa manual.

## Integrare si securitate

Cu profilul `messaging`, migrarea V4 creeaza `device_sync_outbox`. Crearea, editarea, asocierea, dezasocierea si stergerea dispozitivelor produc evenimente `device.changed` pe exchange-ul `sync.events`. Monitoring-service si simulatorul primesc fiecare o copie in propria coada. La cererea `simulator.snapshot.request`, device-service pune din nou toate dispozitivele curente in outbox, astfel incat simulatorul poate reface lista dupa pornire.

Serviciul valideaza semnatura JWT, emitentul, expirarea, tipul token-ului si rolul. `DeviceAccess` verifica proprietarul dispozitivului. Cererile browserului folosesc cookie-ul `access_token`, cu CSRF la modificari; apelurile Bearer explicite folosesc autorizarea din header.

La asociere, `UserServiceClient` transmite token-ul administratorului catre user-service pentru a valida profilul. Un profil inexistent nu poate primi un dispozitiv. Indisponibilitatea user-service impiedica verificarea si este raportata ca eroare de dependenta.

Actualizarile si modificarile asocierii folosesc blocarea inregistrarii pentru a serializa operatiile concurente. Stergerea unui cont este coordonata de auth-service prin `DELETE /internal/users/{userId}/devices`, accesibil numai cu un JWT SERVICE emis pentru auth-service. Endpoint-ul dezasociaza toate dispozitivele in aceeasi tranzactie si raspunde `204`, inclusiv la repetare.

Tabela `device_owners` pastreaza UUID-ul si marcajul `deleted`. Cleanup-ul si asocierile folosesc aceeasi blocare pe proprietar: operatiile deja incepute sunt serializate, iar asocierile ulterioare sunt refuzate cu `409`. Dispozitivele si datele lor sunt pastrate. Nu exista tranzactie distribuita intre baze; auth-service reincearca pasii nereusiti.

## Configurare si pornire

Pornirea recomandata este cea a intregii aplicatii, din `reverse-proxy`:

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\scripts\start.ps1
```

Pasii initiali sunt in [README-ul general](https://gitlab.com/ds2026_30644_breban_vasile/ds2026_30644_breban_vasile_assignment1). `.env` se creeaza din `.env.example` numai daca nu exista deja.

| Variabile | Utilizare |
| --- | --- |
| `DB_NAME`, `DB_USERNAME`, `DB_PASSWORD`, `DB_URL` | Baza PostgreSQL; URL intern cu `device-db:5432` |
| `DB_HOST_PORT`, `APP_HOST_PORT`, `SERVER_PORT` | Porturile bazei si aplicatiei |
| `DEVICE_DB_VOLUME` | Volum extern persistent; exemplu `device-db-data` |
| `USER_SERVICE_URL` | Adresa interna user-service |
| `SYNC_RABBITMQ_HOST`, `SYNC_RABBITMQ_PORT`, `RABBITMQ_USERNAME`, `RABBITMQ_PASSWORD` | Brokerul de sincronizare a utilizatorilor si dispozitivelor |
| `JWT_SECRET`, `JWT_ISSUER` | Aceleasi valori ca in auth-service si user-service |
| `COOKIE_SECURE`, `CORS_ALLOWED_ORIGINS` | Cookie-uri si CORS |
| `SPRING_PROFILES_ACTIVE`, `APP_ENVIRONMENT`, `APP_LOG_LEVEL` | Profil, mediu si loguri |
| `SWAGGER_ENABLED`, `JAVA_TOOL_OPTIONS` | Documentatie API si optiuni JVM |

Compose-ul propriu defineste device-service si device-db, dar device-service depinde si de `sync-rabbitmq` definit in `messaging/compose.yaml`; porniti-l prin Compose-ul principal. Cu profilul `messaging`, serviciul consuma `USER_CREATED`, `USER_UPDATED` si `USER_DELETED` din `sync.device-service.users`, pastreaza utilizatorii activi in `known_users` si cere un snapshot complet la pornire. Un eveniment de stergere blocheaza noi asocieri si elibereaza dispozitivele existente. Daca un utilizator nu a ajuns inca prin RabbitMQ, asocierea foloseste verificarea HTTP existenta prin user-service. Reteaua externa `sd-proxy` si volumul configurat sunt pregatite de scriptul general.

Pentru IDE, configurati explicit variabilele, `DB_URL` cu `localhost:5435` si `USER_SERVICE_URL=http://localhost:8081`. Spring Boot nu importa automat `.env`. Nu porniti doua instante pe acelasi port.

## Documentatie si testare

- [Swagger direct](http://localhost:8082/swagger-ui/index.html).
- [Swagger prin gateway](http://devices.localhost:8000/swagger-ui/index.html).
- [OpenAPI](http://localhost:8082/v3/api-docs).
- [Health](http://localhost:8082/actuator/health).
- Teste: `./mvnw test` sau `.\mvnw.cmd test`, cu Java 21 si Docker pentru Testcontainers.
- [Plan manual de testare](https://gitlab.com/ds2026_30644_breban_vasile/ds2026_30644_breban_vasile_reverseproxy/-/blob/main/docs/PLAN-TESTARE.md) si [testare Docker integrata](https://gitlab.com/ds2026_30644_breban_vasile/ds2026_30644_breban_vasile_reverseproxy/-/blob/main/README.md#testare).

Testele verifica CRUD, asocierea, validarea proprietarului, cautarea, persistenta si accesul pentru roluri diferite. Build-ul imaginii Docker omite testele.

Erori relevante: `400` pentru date/filtre invalide, `401` pentru autentificare lipsa/invalida, `403` pentru operatie interzisa sau CSRF, `404` pentru dispozitiv/profil tinta inexistent si `503` pentru probleme de comunicare cu user-service.
