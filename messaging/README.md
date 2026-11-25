# RabbitMQ pentru sincronizare si monitorizare

`compose.yaml` defineste doi brokeri separati:

| Broker | Scop | AMQP local | Management local |
| --- | --- | --- | --- |
| `data-rabbitmq` | Masuratori de la contor/simulator | 5672 | 15672 |
| `sync-rabbitmq` | Evenimente de sincronizare pentru utilizatori si dispozitive | 5673 | 15673 |

Ambele containere asculta intern pe AMQP `5672` si management `15672`; `sync-rabbitmq` este publicat pe gazda cu porturile diferite din tabel. Celelalte containere se conecteaza prin numele DNS `data-rabbitmq` sau `sync-rabbitmq` din reteaua Docker `sd-proxy`, nu prin IP fix.

Copiati `.env.example` in `.env`, setati o parola si folositi aceleasi credentiale in `user-service`, `device-service`, `monitoring-service` si [simulator](https://gitlab.com/ds2026_30644_breban_vasile/ds2026_30644_breban_vasile_simulator). Activati profilul `messaging` in cele trei microservicii care au acest profil. Compose-ul principal din `reverse-proxy` include ambii brokeri si porneste intregul sistem.

| Broker si exchange | Routing key / producator | Coada / consumator |
| --- | --- | --- |
| `sync-rabbitmq` / `sync.events` | `user.changed` / user-service | `sync.device-service.users` / device-service |
| `sync-rabbitmq` / `sync.events` | `device.changed` / device-service | `sync.monitoring-service` / monitoring-service si `sync.simulator.devices` / simulator |
| `sync-rabbitmq` / `sync.events` | `user.snapshot.request` / device-service | `sync.user.snapshot-requests` / user-service |
| `sync-rabbitmq` / `sync.events` | `simulator.snapshot.request` / simulator | `sync.simulator.snapshot-requests` / device-service |
| `data-rabbitmq` / `meter.readings.exchange` | `meter.readings` / simulator | `meter.readings.queue` / monitoring-service |

`sync.events` si `meter.readings.exchange` sunt exchange-uri de tip topic. Fiecare consumator are propria coada, astfel incat acelasi `device.changed` ajunge atat la monitoring-service, cat si la simulator. User-service si device-service salveaza schimbarile in outbox-uri PostgreSQL in tranzactiile de date, apoi workeri le publica pe broker si marcheaza publicarea dupa confirmare. Cererile de snapshot refac proiectiile dupa pornire. Cozile de mesaje respinse sunt `sync.device-service.users.dlq`, `sync.monitoring-service.dlq` si `meter.readings.dlq`.

Volumele `messaging_data-rabbitmq-volume` si `messaging_sync-rabbitmq-volume` pastreaza datele brokerilor la repornire. Pentru contractele JSON si tratarea mesajelor esuate, consultati [README-ul monitoring-service](https://gitlab.com/ds2026_30644_breban_vasile/ds2026_30644_breban_vasile_monitoringservice) si [README-ul simulatorului](https://gitlab.com/ds2026_30644_breban_vasile/ds2026_30644_breban_vasile_simulator).

Din `reverse-proxy`, verificati brokerii si consumatorii cu `docker compose ps` si `docker compose logs -f data-rabbitmq sync-rabbitmq monitoring-service simulator`. Interfetele de management sunt la `http://localhost:15672` si `http://localhost:15673`, cu utilizatorul si parola din `messaging/.env`.
