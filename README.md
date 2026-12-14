# Energy Management System — Assignments

Acest repository este punctul de intrare pentru proiectul de Sisteme Distribuite. Prezinta arhitectura completa, diagrama de deployment si configuratia comuna a brokerilor RabbitMQ. Codul aplicatiilor este pastrat in repository-uri separate si se cloneaza in directoarele de mai jos.

## Componente si teme

| Tema | Director local | Rol | Cod si documentatie |
| --- | --- | --- | --- |
| 1 | `auth-service` | Login local/Google, JWT si autorizare | [Auth service](https://gitlab.com/ds2026_30644_breban_vasile/ds2026_30644_breban_vasile_authservice) |
| 1 | `user-service` | Profiluri si roluri; publica evenimente de utilizator pentru tema 2 | [User service](https://gitlab.com/ds2026_30644_breban_vasile/ds2026_30644_breban_vasile_userservice) |
| 1 | `device-service` | Dispozitive si asocieri; consuma evenimente de utilizator si publica evenimente de dispozitiv | [Device service](https://gitlab.com/ds2026_30644_breban_vasile/ds2026_30644_breban_vasile_deviceservice) |
| 1, 2 si 3 | `frontend` | Interfata, istoric de consum, alerte si chat de suport | [Frontend](https://gitlab.com/ds2026_30644_breban_vasile/ds2026_30644_breban_vasile_frontend) |
| 1, 2 si 3 | `reverse-proxy` | Traefik, rute API/WebSocket si pornirea stack-ului Docker Compose | [Reverse proxy](https://gitlab.com/ds2026_30644_breban_vasile/ds2026_30644_breban_vasile_reverseproxy) |
| 2 si 3 | `monitoring-service` | Consuma citiri, calculeaza consumul si publica alerte | [Monitoring service](https://gitlab.com/ds2026_30644_breban_vasile/ds2026_30644_breban_vasile_monitoringservice) |
| 2 si 3 | `simulator` | Genereaza valori sintetice pentru dispozitivele active | [Simulator](https://gitlab.com/ds2026_30644_breban_vasile/ds2026_30644_breban_vasile_simulator) |
| 2 | `messaging` | Configureaza brokerii RabbitMQ pentru sincronizare si masuratori | [Configuratie si cozi](messaging/README.md) |
| 3 | `websocket-service` | Livreaza alertele si raspunsurile AI catre clientii conectati prin WebSocket | [WebSocket service](https://gitlab.com/ds2026_30644_breban_vasile/ds2026_30644_breban_vasile_websocketservice) |
| 3 | `customer-support-service` | Raspunsuri directe pentru 11 reguli si raspunsuri AI asincrone | [Customer support service](https://gitlab.com/ds2026_30644_breban_vasile/ds2026_30644_breban_vasile_customersupportservice) |
| 3 | `load-balancing-service` | Distribuie citirile dupa deviceId catre trei cozi monitoring | [Load balancing service](https://gitlab.com/ds2026_30644_breban_vasile/ds2026_30644_breban_vasile_loadbalancingservice) |

Tema 2 extinde serviciile din tema 1. Modificarile pentru sincronizare sunt in `user-service` si `device-service`, iar pagina de istoric este in `frontend`; aceste componente nu sunt duplicate aici.

## Arhitectura

Browserul trimite cererile prin Traefik catre frontend si API-uri. Fiecare microserviciu are propria baza PostgreSQL. `user-service` publica evenimente despre utilizatori, iar `device-service` le consuma si publica evenimente despre dispozitive pe brokerul de sincronizare. Cele trei simulatoare impart dispozitivele determinist si trimit masuratori in coada centrala. `load-balancing-service` repartizeaza citirile dupa `deviceId` catre trei cozi, fiecare consumata de o instanta monitoring. Instantele impart aceeasi baza si Traefik distribuie cererile HTTP catre ele. `customer-support-service` raspunde prin reguli sau AI si gestioneaza chatul client–admin prin WebSocket; `websocket-service` livreaza alertele si raspunsurile AI.

![Diagrama de deployment](deployment-diagram.drawio.png)

[Deschide diagrama editabila in draw.io](deployment-diagram.drawio) · [Export PNG](deployment-diagram.drawio.png)

Diagrama prezinta stack-ul temei 3, cu 21 de containere: trei simulatoare, trei replici monitoring, serviciul de load balancing, serviciul WebSocket, serviciul de suport, cinci baze PostgreSQL si doi brokeri RabbitMQ, alaturi de celelalte servicii. Replicile monitoring folosesc aceeasi baza de date. Conexiunile dintre containere folosesc numele serviciilor Docker, nu IP-uri fixe. `8000:80` inseamna portul 8000 pe gazda si portul 80 in container.

## Pornire locala

Este necesar Docker Desktop cu Docker Compose care suporta `include`. Cloneaza cele zece repository-uri ale aplicatiilor in interiorul acestui director, pastrand exact numele directoarelor din tabel; `messaging` se afla deja aici. De exemplu:

```powershell
git clone https://gitlab.com/ds2026_30644_breban_vasile/ds2026_30644_breban_vasile_authservice.git auth-service
git clone https://gitlab.com/ds2026_30644_breban_vasile/ds2026_30644_breban_vasile_userservice.git user-service
git clone https://gitlab.com/ds2026_30644_breban_vasile/ds2026_30644_breban_vasile_deviceservice.git device-service
git clone https://gitlab.com/ds2026_30644_breban_vasile/ds2026_30644_breban_vasile_frontend.git frontend
git clone https://gitlab.com/ds2026_30644_breban_vasile/ds2026_30644_breban_vasile_reverseproxy.git reverse-proxy
git clone https://gitlab.com/ds2026_30644_breban_vasile/ds2026_30644_breban_vasile_monitoringservice.git monitoring-service
git clone https://gitlab.com/ds2026_30644_breban_vasile/ds2026_30644_breban_vasile_simulator.git simulator
git clone https://gitlab.com/ds2026_30644_breban_vasile/ds2026_30644_breban_vasile_loadbalancingservice.git load-balancing-service
git clone https://gitlab.com/ds2026_30644_breban_vasile/ds2026_30644_breban_vasile_customersupportservice.git customer-support-service
git clone https://gitlab.com/ds2026_30644_breban_vasile/ds2026_30644_breban_vasile_websocketservice.git websocket-service
```

La prima pornire, copiaza `.env.example` in `.env` in fiecare serviciu backend, in `simulator`, `messaging` si `reverse-proxy`. Completeaza parolele, foloseste acelasi `JWT_SECRET`/`JWT_ISSUER` in backend-uri si aceleasi credentiale RabbitMQ in serviciile care comunica prin broker. Configureaza `GEMINI_API_KEY` numai in `customer-support-service/.env`. Fisierele `.env` sunt locale si nu se publica.

Din `reverse-proxy`:

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\scripts\start.ps1
docker compose ps
docker compose logs -f simulator monitoring-service
```

Aplicatia este la [http://localhost:8000](http://localhost:8000). Configuratia detaliata, primul administrator si testele integrate sunt documentate in [README-ul reverse-proxy](https://gitlab.com/ds2026_30644_breban_vasile/ds2026_30644_breban_vasile_reverseproxy). Cele doua interfete RabbitMQ sunt la [localhost:15672](http://localhost:15672) si [localhost:15673](http://localhost:15673).

Volumele Docker pastreaza bazele si datele brokerilor intre reporniri. Masuratorile sunt sintetice; simulatorul nu genereaza retroactiv valori pentru perioadele in care calculatorul este oprit sau in sleep.

## Verificare

- [Planul de testare](https://gitlab.com/ds2026_30644_breban_vasile/ds2026_30644_breban_vasile_reverseproxy/-/blob/main/docs/PLAN-TESTARE.md) acopera scenariile manuale din interfata si API.
- Din directorul general, `python .\reverse-proxy\tests\docker-smoke.py` ruleaza testul de integrare cu containere temporare.
- README-ul fiecarui repository explica API-ul, configuratia si testele proprii.
