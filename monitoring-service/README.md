# Monitoring service

Pentru tema 3, trei servicii `monitoring-service`, `monitoring-2` si `monitoring-3` folosesc aceeasi imagine si aceeasi baza PostgreSQL. Fiecare consuma propria coada configurata prin `INGEST_QUEUE` (`ingest.monitoring.1/2/3`). `load-balancing-service` citeste coada centrala si repartizeaza stabil citirile dupa `device_id`. Traefik distribuie separat cererile HTTP catre cele trei instante. Sumele orare si alertele raman persistente si idempotente in baza comuna.
Raspunsurile HTTP includ `X-Monitoring-Replica`, astfel incat se poate demonstra distributia facand cereri repetate prin Traefik.

Microserviciul primeste masuratori de energie prin RabbitMQ, le salveaza in PostgreSQL si ofera consumul orar al unui dispozitiv pentru o zi. Pastreaza propria baza de date. Nu citeste baza `device-service`.

Acest repository se cloneaza local langa [simulator](https://gitlab.com/ds2026_30644_breban_vasile/ds2026_30644_breban_vasile_simulator), `messaging`, `device-service` si `reverse-proxy`, deoarece Compose-ul principal foloseste cai relative catre aceste directoare.

## Fluxul datelor

1. `device-service` scrie automat in `device_sync_outbox` o copie a dispozitivului la creare, modificare, asociere, dezasociere sau stergere. Migratia V4 adauga si dispozitivele deja existente.
2. Cand profilul `messaging` este activ, un worker publica aceste evenimente pe brokerul `sync-rabbitmq`, exchange `sync.events`, routing key `device.changed`. Randul din outbox este marcat publicat doar dupa confirmarea brokerului. Evenimentele au un `eventId` crescator; monitoring ignora copiile intarziate.
3. Monitoring consuma evenimentele din `sync.monitoring-service` si actualizeaza copia locala `monitored_devices`. Un dispozitiv sters devine inactiv; istoricul ramane in baza.
4. Aplicatia separata [simulator](https://gitlab.com/ds2026_30644_breban_vasile/ds2026_30644_breban_vasile_simulator) sau un contor real publica masuratorile pe brokerul `data-rabbitmq`, exchange `meter.readings.exchange`, routing key `meter.readings`. Monitoring le consuma din `meter.readings.queue`.
5. Fiecare masuratoare este inserata o singura data, dupa perechea `(device_id, measured_at)`. In aceeasi tranzactie creste totalul orei UTC in `hourly_consumption`. Constrangerile unice si `ON CONFLICT` previn dublarea la retransmitere si pierderea actualizarilor concurente.
6. `GET /api/consumption/daily` citeste cele 24 de intervale orare. Lipsa unei masuratori este reprezentata prin `null`, nu prin zero.

O masuratoare reprezinta energia consumata in intervalul raportat, in kWh, nu valoarea cumulativa a contorului. `maxConsumption` este pragul de energie in kWh pentru o ora. Dupa inserarea unei citiri noi, serviciul compara totalul orar UTC actualizat cu pragul. Prima depasire a unui dispozitiv asociat unui utilizator creeaza un singur rand in `overconsumption_alerts` pentru acea ora, in aceeasi tranzactie cu citirea si suma. Dupa commit, publisherul incearca imediat sa trimita alerta pe `alerts.exchange`; o verificare la fiecare secunda recupereaza esecurile. Randul este marcat publicat numai dupa confirmarea brokerului. `GET /api/consumption/alerts` intoarce ultimele 50 de alerte vizibile utilizatorului curent.

## Configurare si pornire

Sunt necesare Java 21, PostgreSQL 17, cele doua instante RabbitMQ si acelasi `JWT_SECRET`/`JWT_ISSUER` ca in `auth-service`. Pentru Docker, copiati fisierele `.env.example` in `.env` pentru `messaging` si `monitoring-service`. Completati parolele, copiati secretul JWT existent si puneti aceeasi parola RabbitMQ in `messaging`, `user-service`, `device-service`, `monitoring-service` si `simulator`. In profilul activ al `device-service` si `monitoring-service` trebuie inclus `messaging` (de exemplu `prod,messaging`). Conexiunea interna la brokerul de sincronizare foloseste `SYNC_RABBITMQ_HOST=sync-rabbitmq`, `SYNC_RABBITMQ_PORT=5672`.

Din `reverse-proxy`, `powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\scripts\start.ps1` construieste si porneste toate serviciile in acelasi proiect Compose, inclusiv cele doua broker-e, baza monitoring si simulatorul. `reverse-proxy/.env.example` include adresa interna `MONITORING_SERVICE_URL`. Pentru instalatii existente, Compose foloseste implicit `http://monitoring-service:8084`.

Daca ati pornit anterior `messaging` si `monitoring-service` ca proiecte Compose separate, opriti containerele acestora inainte de pornirea Compose principal, ca sa eliberati porturile 5672/5673/5437/8084. Volumele au nume fixe si pastreaza datele; nu folositi `down -v`.

Pentru rulare in IDE, porniti bazele si broker-ele din Compose, apoi setati variabilele din `.env.example` in configuratia de Run. Folositi `DB_URL=jdbc:postgresql://localhost:5437/monitoring_db`, `DATA_RABBITMQ_HOST=localhost`, `DATA_RABBITMQ_PORT=5672`, `SYNC_RABBITMQ_HOST=localhost`, `SYNC_RABBITMQ_PORT=5673`. Fisierul `.env` nu este incarcat automat de IntelliJ. Profilul `dev` singur dezactiveaza consumatorii RabbitMQ; `dev,messaging` ii activeaza.

Verificare: `GET http://localhost:8084/actuator/health`. Migrarile Flyway creeaza `monitored_devices`, `energy_readings`, `hourly_consumption`; in `device-service`, V4 creeaza outbox-ul. Portul bazei monitoring pe gazda este `5437`.

## Contracte RabbitMQ

Evenimentul de sincronizare este o fotografie completa a dispozitivului, nu un patch:

```json
{"eventId":12,"eventType":"DEVICE_UPDATED","deviceId":"550e8400-e29b-41d4-a716-446655440000","name":"Meter","maxConsumption":5.0,"userId":null}
```

`eventType` poate fi `DEVICE_CREATED`, `DEVICE_UPDATED`, `DEVICE_DELETED`, `DEVICE_ASSIGNED` sau `DEVICE_UNASSIGNED`. Publisher-ul actual emite `CREATED`, `UPDATED` si `DELETED`; schimbarea proprietarului este un `UPDATED` cu `userId` curent. `eventId` lipsa este acceptat pentru probe manuale, dar nu ofera protectie la evenimente livrate in alta ordine.

Mesajul de masurare:

```json
{"timestamp":1795255800000,"device_id":"550e8400-e29b-41d4-a716-446655440000","measurement_value":0.45}
```

Timestamp-ul este numeric, in milisecunde Unix, conform cerintei temei; mesajele vechi cu timestamp ISO-8601 sunt inca acceptate. UUID-ul trebuie sa existe in copia monitoring, iar valoarea trebuie sa fie nenegativa. Publicati prin exchange si routing key, dupa ce sincronizarea dispozitivului a ajuns in monitoring. Mesajele invalide, cele pentru dispozitive necunoscute si cele esuate ajung in `meter.readings.dlq`; evenimentele de sincronizare esuate ajung in `sync.monitoring-service.dlq`. Pentru reexecutie, corectati cauza si republicati mesajul pe exchange-ul de origine. Nu trimiteti direct in coada principala.

Dupa procesarea unei masuratori, consumatorul afiseaza in consola si in log identificatorul dispozitivului, timestamp-ul si energia primita. Astfel se pot verifica mesajele extrase din coada cu `docker compose logs -f monitoring-service`.

## API si acces

`GET http://localhost:8000/api/consumption/daily?deviceId=<uuid>&date=2026-11-21`

Exemplu de raspuns prescurtat:

```json
{"deviceId":"550e8400-e29b-41d4-a716-446655440000","date":"2026-11-21","hourlyConsumption":[{"hour":0,"energyKwh":null},{"hour":1,"energyKwh":0.45}]}
```

Raspunsul real contine toate cele 24 de ore UTC (`0` pana la `23`). Gateway-ul cere o sesiune valida prin ForwardAuth. Serviciul valideaza separat JWT-ul HS256 din cookie-ul `access_token` sau din header-ul Bearer. Clientul poate vedea numai dispozitivele care ii sunt asociate acum; administratorul poate vedea orice dispozitiv activ. Fara autentificare: `401`; dispozitiv inexistent, sters sau apartinand altui client: `404`.

Erorile HTTP au acelasi format JSON ca in celelalte servicii (`timestamp`, `status`, `error`, `message`, `path`, `validationErrors`). `LoggingAspect` inregistreaza metoda, ruta, durata si tipul erorii pentru apelurile controllerului, fara parametrii cererii sau datele de consum. `logback-spring.xml` scrie in consola si in `./logs/monitoring-service.log`, cu rotatie zilnica si la 10 MB, pastrand implicit 7 zile. In Docker, directorul `logs` este montat din proiect. Nivelul aplicatiei se poate seta cu `APP_LOG_LEVEL`.

## Verificari si limite

`.\mvnw.cmd test` ruleaza testele unitare. Pentru un test complet este necesar Docker cu PostgreSQL si RabbitMQ. Verificati un dispozitiv sincronizat, publicati doua masuratori in aceeasi ora, republicati una si confirmati ca totalul creste o singura data. Testati apoi un client strain (`404`) si un administrator (`200`).

Simulatorul de demonstratie este in directorul `simulator` si porneste din acelasi Compose principal. Nu exista inca alerte de depasire, recuperare automata a mesajelor din DLQ sau recalculare daca o masuratoare deja salvata este corectata ulterior cu acelasi timestamp. Orele sunt definite in UTC, inclusiv la trecerile la ora de vara.
