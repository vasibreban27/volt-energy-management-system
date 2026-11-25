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
3. Simulatorul consuma evenimentele din coada sa `sync.simulator.devices`, apoi tine in memorie UUID-urile active. Primeste si modificarile ulterioare: dispozitive noi, modificate sau sterse.

Sunt incluse si dispozitivele momentan neasociate unui utilizator. Dupa o repornire, cererea de la pasul 1 reface lista, chiar daca simulatorul a ratat evenimente in timpul opririi.

Masuratorile merg prin celalalt broker, `data-rabbitmq`, pe exchange-ul `meter.readings.exchange`, routing key `meter.readings`. `monitoring-service` le consuma din `meter.readings.queue`.

| Variabila | Rol | Valoare implicita |
| --- | --- | --- |
| `SAMPLE_INTERVAL` | Intervalul dintre masuratori | `10m` |
| `SIMULATOR_TIME_ZONE` | Fusul orar folosit pentru profilul zi/noapte | `Europe/Bucharest` |
| `DATA_RABBITMQ_HOST`, `DATA_RABBITMQ_PORT` | Brokerul masuratorilor | `data-rabbitmq:5672` in Docker |
| `SYNC_RABBITMQ_HOST`, `SYNC_RABBITMQ_PORT` | Brokerul evenimentelor de dispozitiv | `sync-rabbitmq:5672` in Docker |
| `RABBITMQ_USERNAME`, `RABBITMQ_PASSWORD` | Credentialele comune ale brokerilor | aceleasi ca in `messaging/.env` |

Conexiunile sunt definite in `src/main/java/ro/utcn/ds/simulator/config/RabbitConfig.java`, iar variabilele in `src/main/resources/application.yaml`.

## Generarea valorilor

Spring ruleaza un singur thread de scheduling (`measurement-generator-*`), configurat in `src/main/resources/application.yaml`. Metoda `publishForActiveDevices` din `generator/MeasurementGenerator.java` incepe la 5 secunde dupa pornire, apoi ruleaza cu `fixedDelay` de 10 minute dupa terminarea fiecarei executii. Daca lista de dispozitive nu a sosit inca, prima executie nu trimite nimic; urmatoarea incearca din nou. Generatorul parcurge toate UUID-urile active si trimite o masuratoare pentru fiecare. La prima masuratoare a unui dispozitiv alege aleatoriu o putere de baza intre 0,4 si 1,2 kW, pe care o pastreaza cat timp dispozitivul este activ. Aplica un profil simplu dupa ora locala: consum redus intre 00:00 si 05:59, normal ziua, mai mare intre 17:00 si 22:59, plus o fluctuatie aleatoare de +/-5%. Energia trimisa este puterea rezultata inmultita cu durata intervalului in ore, in kWh.

Timestamp-ul vine din ceasul sistemului si este trimis ca numar de milisecunde Unix. Daca publicarea esueaza, acelasi mesaj este reincercat la urmatorul interval. `monitoring-service` insumeaza valorile primite pe ore. Pentru o demonstratie rapida puteti micsora `SAMPLE_INTERVAL`, iar energia per mesaj se recalculeaza pentru noul interval.

Exemplu de mesaj:

```json
{"timestamp":1795428000000,"device_id":"20000000-0000-4000-8000-000000000001","measurement_value":0.154872}
```

Pentru a rula testele: `./mvnw test` (sau `.\mvnw.cmd test` in PowerShell).

## IntelliJ IDEA

Deschideti `pom.xml` ca proiect Maven sau folositi **Add as Maven Project** pe fisierul `pom.xml`. Selectati JDK 21 pentru Project SDK si Maven importer. IntelliJ IDEA 2024.2.1 foloseste Maven 3.9.8 inclus in IDE; proiectul are Maven Wrapper 3.9.8 pentru compatibilitate. Daca schimbati versiunea Maven din setarile IDE, inchideti si redeschideti proiectul ca sa fie repornit procesul de import, apoi folositi **Reload All Maven Projects**.
