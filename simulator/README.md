# Simulator de masuratori

Aplicatie Java 21 / Spring Boot care genereaza valori sintetice de consum pentru toate dispozitivele active din `device-service`. Porneste impreuna cu stack-ul principal. Nu trebuie introdus manual niciun UUID.

Acest repository se cloneaza local langa [monitoring-service](https://gitlab.com/ds2026_30644_breban_vasile/ds2026_30644_breban_vasile_monitoringservice), `messaging`, `device-service` si `reverse-proxy`, deoarece Compose-ul principal foloseste cai relative catre aceste directoare.

## Pornire

Din directorul `simulator`, pregatiti `.env` si puneti aceeasi parola RabbitMQ ca in `messaging/.env`:

```powershell
if (-not (Test-Path .env)) { Copy-Item .env.example .env }
# Puneti in .env aceeasi parola RabbitMQ ca in messaging/.env.
```

Porniti toate aplicatiile din `reverse-proxy` cu `powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\scripts\start.ps1`. Simulatorul va aparea in acelasi proiect Compose, `energy-management-app`. Urmariti-l cu `docker compose logs -f simulator` din directorul `reverse-proxy`. Pentru oprire: `docker compose stop` din `reverse-proxy`.

Local, aplicatia poate fi pornita cu `.\mvnw.cmd spring-boot:run` in PowerShell dupa configurarea variabilelor de mediu si pornirea brokerilor. In afara containerelor, porturile implicite ale brokerilor sunt `localhost:5672` pentru masuratori si `localhost:5673` pentru sincronizare.

## Dispozitivele si conexiunile

Simulatorul nu acceseaza baza de date sau API-ul `device-service`. Ambele folosesc brokerul `sync-rabbitmq`:

1. La pornire, simulatorul publica o cerere pe `sync.events` cu routing key `simulator.snapshot.request`.
2. `device-service` pune in outbox evenimente pentru toate dispozitivele curente si le publica pe `sync.events` cu routing key `device.changed`.
3. Simulatorul consuma evenimentele din coada sa `sync.simulator.devices` (sau `sync.simulator.devices.<index>` cand ruleaza mai multe instante), apoi tine in memorie UUID-urile, numele si starea dispozitivelor. Primeste si modificarile ulterioare: dispozitive noi, modificate sau sterse.

Sunt incluse si dispozitivele momentan neasociate unui utilizator. Dupa o repornire, cererea de la pasul 1 reface lista, chiar daca simulatorul a ratat evenimente in timpul opririi.

Masuratorile merg prin celalalt broker, `data-rabbitmq`, pe exchange-ul `meter.readings.exchange`, routing key `meter.readings`. `monitoring-service` le consuma din `meter.readings.queue`.

| Variabila | Rol | Valoare implicita |
| --- | --- | --- |
| `SAMPLE_INTERVAL` | Intervalul dintre masuratori; minimum 1s si divizor exact al unei ore | `10m` |
| `SIMULATOR_TIME_ZONE` | Fusul orar folosit pentru profilul zi/noapte | `Europe/Bucharest` |
| `SIMULATOR_INSTANCE_INDEX`, `SIMULATOR_INSTANCE_COUNT` | Partitia detinuta de instanta; indexul este intre 0 si count - 1 | `0`, respectiv `1` |
| `DATA_RABBITMQ_HOST`, `DATA_RABBITMQ_PORT` | Brokerul masuratorilor | `data-rabbitmq:5672` in Docker |
| `SYNC_RABBITMQ_HOST`, `SYNC_RABBITMQ_PORT` | Brokerul evenimentelor de dispozitiv | `sync-rabbitmq:5672` in Docker |
| `RABBITMQ_USERNAME`, `RABBITMQ_PASSWORD` | Credentialele comune ale brokerilor | aceleasi ca in `messaging/.env` |

Conexiunile sunt definite in `src/main/java/ro/utcn/ds/simulator/config/RabbitConfig.java`, iar variabilele in `src/main/resources/application.yaml`.

## Generarea valorilor

Spring ruleaza un singur thread de scheduling (`measurement-generator-*`), configurat in `src/main/resources/application.yaml`. Metoda `publishForActiveDevices` incepe la 5 secunde dupa pornire, apoi ruleaza cu `fixedDelay` egal cu `SAMPLE_INTERVAL`. Daca lista de dispozitive nu a sosit inca, urmatoarea executie incearca din nou. Fiecare citire reprezinta energia pentru un interval, in kWh, calculata din puterea in kW inmultita cu durata intervalului in ore. `maxConsumption` din device-service trebuie interpretat ca prag de energie in kWh pentru o ora; comparatia si alerta vor fi implementate in monitoring.

Profilul depinde de numele dispozitivului: frigiderul alterneaza compresorul activ/inactiv, masina de spalat are un ciclu seara, iar alte dispozitive au o sarcina generala cu profil zi/noapte. Factorul individual si fluctuatiile pe interval sunt derivate determinist din UUID si interval. Astfel, seriile aparatelor au comportamente diferite, iar reluarea aceleiasi citiri produce exact aceeasi valoare. Valorile individuale se pot repeta in mod firesc; nu este impusa unicitatea numerica artificiala.

Timestamp-ul este inceputul intervalului aliniat la ceasul Unix, trimis ca numar de milisecunde. Nu se publica de doua ori acelasi interval in aceeasi rulare. Daca publicarea esueaza, acelasi mesaj este reincercat; dupa repornire, aceeasi pereche dispozitiv/interval are aceeasi valoare si monitoring o deduplica. Pentru o demonstratie rapida puteti micsora `SAMPLE_INTERVAL`, iar energia per mesaj se recalculeaza pentru noul interval. Logul de publicare arata UUID-ul, profilul, timestamp-ul, energia si instanta.

Pentru mai multe instante, porniti cate un proces cu acelasi `SIMULATOR_INSTANCE_COUNT` si indexuri distincte `0..count-1`. Fiecare instanta declara propria coada de sincronizare, primeste toate evenimentele despre dispozitive si publica doar pentru UUID-urile la care `floorMod(UUID.hashCode(), count) == index`. Configurati simultan toate instantele; schimbarea lui `count` necesita actualizarea coordonata a tuturor si poate schimba apartenenta dispozitivelor. Configuratia Compose/Swarm pentru replici va fi adaugata in etapa de deployment.

Exemplu de mesaj:

```json
{"timestamp":1795428000000,"device_id":"20000000-0000-4000-8000-000000000001","measurement_value":0.154872}
```

Pentru a rula testele: `./mvnw test` (sau `.\mvnw.cmd test` in PowerShell).

## IntelliJ IDEA

Deschideti `pom.xml` ca proiect Maven sau folositi **Add as Maven Project** pe fisierul `pom.xml`. Selectati JDK 21 pentru Project SDK si Maven importer. IntelliJ IDEA 2024.2.1 foloseste Maven 3.9.8 inclus in IDE; proiectul are Maven Wrapper 3.9.8 pentru compatibilitate. Daca schimbati versiunea Maven din setarile IDE, inchideti si redeschideti proiectul ca sa fie repornit procesul de import, apoi folositi **Reload All Maven Projects**.
