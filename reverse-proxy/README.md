# Infrastructura Docker si reverse proxy

Acest proiect orchestreaza aplicatia Energy Management System si configureaza Traefik drept punct de intrare HTTP si WebSocket. Proiectul Docker Compose se numeste `energy-management-app` si include trei simulatoare, routerul de masuratori, trei instante monitoring cu o singura baza, websocket-service, customer-support-service, cele doua instante RabbitMQ, frontend-ul si reverse-proxy.

Pentru descrierea arhitecturii si prima configurare consultati [README-ul general](https://gitlab.com/ds2026_30644_breban_vasile/ds2026_30644_breban_vasile_assignment1).

## Organizare

```text
reverse-proxy/
  .env.example                    # Model de configurare fara secrete
  compose.yaml                    # Orchestrare si includerea backend-urilor si brokerilor
  config/
    dynamic.yaml                  # Rute Traefik, servicii si ForwardAuth
  scripts/
    start.ps1                     # Validare, resurse externe, build si pornire
    promote-admin.ps1             # Promovarea unui cont existent
    sql/
      seed-demo-credentials.sql   # Credentiale demonstrative hash-uite
  docs/
    PLAN-TESTARE.md                # Scenarii manuale frontend/API
  tests/
    docker-smoke.py                # Integrare cu containere si date temporare
    docker-browser.mjs             # Browser real pentru mediul temporar
    smoke.py                       # Verificare alternativa cu procese Java
  backups/                         # Backup-uri locale, excluse din Git
```

`.env` contine configuratia privata locala si nu se publica. Backup-urile nu sunt necesare pentru pornire si nu sunt incluse in imagini.

## Prerechizite si configurare

Sunt necesare Docker Desktop pornit si Docker Compose cu suport pentru `include`. Directoarele `auth-service`, `user-service`, `device-service`, `monitoring-service`, `load-balancing-service`, `customer-support-service`, `websocket-service`, `messaging`, `simulator`, `frontend` si `reverse-proxy` trebuie sa fie alaturate.

La prima instalare, creati cate un `.env` din `.env.example` pentru backend-uri, `load-balancing-service`, `websocket-service`, `messaging`, `simulator` si acest proiect, fara a suprascrie fisierele existente. Completati parolele bazelor si aceleasi valori `JWT_SECRET` si `JWT_ISSUER` in toate backend-urile. Puneti aceleasi credentiale RabbitMQ in `messaging`, `user-service`, `device-service`, `monitoring-service`, `load-balancing-service`, `customer-support-service`, `websocket-service` si `simulator`. Pentru AI, configurati `GEMINI_API_KEY` numai in `customer-support-service/.env`. Pasii completi sunt in README-ul general si in `customer-support-service/README.md`.

Variabile din `reverse-proxy/.env`:

| Variabila | Valoare din exemplu / rol |
| --- | --- |
| `COMPOSE_PROJECT_NAME` | `energy-management-app`, gruparea containerelor |
| `GATEWAY_PORT` | `8000`, acces la aplicatie si API |
| `TRAEFIK_DASHBOARD_PORT` | `8088`, dashboard local |
| `AUTH_SERVICE_URL` | `http://auth-service:8083`, tinta interna Traefik |
| `USER_SERVICE_URL` | `http://user-service:8081`, tinta interna Traefik |
| `DEVICE_SERVICE_URL` | `http://device-service:8082`, tinta interna Traefik |
| `MONITORING_SERVICE_URL` | `http://monitoring-service:8084`, tinta interna Traefik |
| `MONITORING_2_URL`, `MONITORING_3_URL` | tintele celorlalte doua instante monitoring |
| `WEBSOCKET_SERVICE_URL` | `http://websocket-service:8085`, tinta interna pentru `/ws/alerts` |
| `CUSTOMER_SUPPORT_SERVICE_URL` | `http://customer-support-service:8086`, tinta interna pentru `/api/support/messages` |
| `VITE_GOOGLE_AUTH_BASE_URL` | `http://localhost:8083`, adresa publica Google folosita la build frontend |

Compose-ul general include compose-urile backend prin cai relative si foloseste explicit `.env` din fiecare proiect. Valorile sunt preluate din configuratie, fara fallback-uri in fisierele Compose. Variabilele setate numai in Run Configuration din IDE nu sunt automat disponibile Docker Compose.

## Pornire si administrare

Din acest director:

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\scripts\start.ps1
```

Scriptul:

1. Valideaza configuratia Compose si variabilele necesare.
2. Verifica acelasi secret si acelasi emitent JWT in serviciile backend, plus credentialele RabbitMQ inclusiv pentru simulator si suport.
3. Creeaza retelele si volumele externe care lipsesc.
4. Construieste imaginile si porneste toate containerele, inclusiv customer-support-service, websocket-service si simulatorul, in proiectul `energy-management-app`.
5. Asteapta bazele si brokerii, apoi porneste backend-urile pe rand, pentru a evita supraincarcarea Docker Desktop la pornirea la rece. Fiecare etapa asteapta healthcheck-urile cel mult 300 de secunde.

Pentru imagini deja actualizate:

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\scripts\start.ps1 -NoBuild
```

Comenzi uzuale:

```powershell
docker compose config --quiet
docker compose ps
docker compose logs -f auth-service user-service device-service monitoring-service customer-support-service simulator
docker compose stop
docker compose down
```

Comenzile Compose directe presupun existenta resurselor externe. La prima pornire folositi scriptul, care le pregateste. Executia cu `-ExecutionPolicy Bypass` se aplica procesului PowerShell lansat, fara schimbarea permanenta a politicii sistemului.

## Rute si autorizare

Traefik 3.6 foloseste configuratia din `config/dynamic.yaml`, montata read-only, prin file provider. Nu necesita acces la socket-ul Docker.

| Cerere | Destinatie |
| --- | --- |
| Pagini si fisiere statice, in afara prefixelor rezervate | Frontend Nginx |
| `/api/auth/...`, fara endpoint-ul intern `authorize` | Auth-service |
| `/api/users` si subrute | User-service |
| `/api/devices` si subrute | Device-service |
| `/api/consumption/daily` | Monitoring-service |
| `/api/consumption/alerts` | Monitoring-service |
| `/api/support/messages` | Customer-support-service |
| `/api/support/conversations` si subrute | Customer-support-service |
| `/ws/alerts`, `/ws/support` | WebSocket-service |
| `/ws/chat` | Customer-support-service |

Pentru monitoring, Traefik are trei servere HTTP în același load balancer. Fiecare răspuns include `X-Monitoring-Replica`; cererile repetate prin gateway arată distribuția. Aceasta este separată de hash-ul pe `deviceId` folosit de routerul RabbitMQ.
| `/oauth2/...`, `/login/oauth2/...` | Auth-service, flux OAuth2 |
| Host `users.localhost`, `/swagger-ui...` si `/v3/api-docs...` | Documentatia user-service |
| Host `devices.localhost`, aceleasi prefixe | Documentatia device-service |

Rutele API folosesc ForwardAuth catre `/api/auth/authorize`. Verificarea din auth-service permite rutele publice necesare si valideaza accesul la cele protejate. Sunt transmise informatiile de autentificare, cookie-urile, originea si token-ul CSRF; headerele de proxy furnizate de client nu sunt acceptate ca sursa de incredere.

Verificarea consulta si contul/profilul/rolul actual. Backend-urile valideaza in continuare JWT-ul si regulile proprii. Endpoint-ul intern de autorizare si prefixele API fara ruta configurata, de exemplu `/api/unknown`, nu ajung la fallback-ul SPA; gateway-ul raspunde `404` pentru acestea.

## Adrese locale

| Componenta | Adresa |
| --- | --- |
| Frontend | [http://localhost:8000/login](http://localhost:8000/login) |
| Dashboard Traefik | [http://localhost:8088/dashboard/](http://localhost:8088/dashboard/) |
| Swagger auth | [http://localhost:8083/swagger-ui/index.html](http://localhost:8083/swagger-ui/index.html) |
| Swagger users prin gateway | [http://users.localhost:8000/swagger-ui/index.html](http://users.localhost:8000/swagger-ui/index.html) |
| Swagger devices prin gateway | [http://devices.localhost:8000/swagger-ui/index.html](http://devices.localhost:8000/swagger-ui/index.html) |

Backend-urile sunt publicate local si pe 8083/8081/8082/8084/8086. PostgreSQL foloseste 5436/5434/5435/5437/5438, iar cei doi brokeri RabbitMQ folosesc 5672/15672 si 5673/15673. Toate maparile sunt legate de `127.0.0.1`; frontend-ul si simulatorul nu publica porturi.

Cookie-urile de pe `localhost` nu sunt trimise automat pe `users.localhost` sau `devices.localhost`. Pentru testele API din Swagger folositi metoda de autorizare expusa de documentatia serviciului. Cererile autentificate prin cookie au nevoie de CSRF la modificari.

## Retele si pastrarea datelor

- `sd-proxy`: retea externa comuna pentru gateway, frontend, backend-uri, simulator si brokeri.
- `auth-data`, `user-data`, `device-data`, `monitoring-data`, `support-data`: retele separate pentru fiecare baza si backend-ul sau.
- Volume externe: `sd-auth-db-data`, `user-db-data`, `device-db-data`, `monitoring-service_monitoring-db-data`, `messaging_data-rabbitmq-volume` si `messaging_sync-rabbitmq-volume`, conform exemplelor de configuratie.

Numele volumelor sunt controlate de `.env` din serviciile respective. Schimbarea numelui poate selecta o baza goala diferita. Oprirea sau recrearea containerelor pastreaza datele daca sunt reutilizate aceleasi volume.

Nu stergeti volumele sau backup-urile pentru curatarea containerelor. Containerele oprite nu ocupa RAM pentru procese active; imaginile si volumele ocupa spatiu pe disc. Modificarea parolei in `.env` nu schimba parola unei baze PostgreSQL deja initializate.

## Primul administrator si date demo

Inregistrati un cont local din frontend, apoi promovati username-ul ales:

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\scripts\promote-admin.ps1 -Username demo.student
```

Scriptul verifica profilul si existenta unui cont activ cu parola sau Google, apoi modifica rolul in ADMIN. Este necesar logout/login pentru emiterea unui nou JWT. Credentialele si dispozitivele existente sunt pastrate.

Migrarile user-service si device-service introduc profiluri/dispozitive demonstrative, fara a crea automat credentiale. `scripts/sql/seed-demo-credentials.sql` este un script optional pentru opt conturi seed, contine hash-uri BCrypt si foloseste `ON CONFLICT (user_id) DO NOTHING`. Nu este rulat de Compose sau de scriptul de pornire. Parolele in clar nu sunt publicate in documentatie. Pentru o instalare noua, folositi inregistrarea si promovarea de mai sus, apoi creati conturi complete din admin.

## Stergere distribuita

Actiunea din frontend foloseste `DELETE /api/auth/admin/users/{id}`; accesul necesita ADMIN si CSRF. Raspunsul `202` indica o operatie persistenta in curs. Vechiul DELETE direct in user-service este refuzat administratorilor. Prefixul `/internal/` nu este rutat spre servicii sau frontend.

Auth-service apeleaza intern device-service prin `DEVICE_SERVICE_BASE_URL`, dezasociaza dispozitivele, sterge profilul si elimina credentialele/token-urile. Acesta genereaza token-uri SERVICE la fiecare apel, inclusiv dupa restart. Configuratia din `.env` include `ACCOUNT_DELETION_POLL_INTERVAL=5s`, `ACCOUNT_DELETION_RETRY_DELAY=10s` si `ACCOUNT_DELETION_MAX_RETRY_DELAY=5m`.

Migrarile noi adauga `account_deletions` in auth-db si `device_owners` in device-db, fara stergerea datelor existente. Progresul si marcajele pentru UUID-uri supravietuiesc restarturilor prin volumele persistente.

Testul Docker verifica si stergerea cu device-service oprit, restartul auth-service, reluarea dupa indisponibilitatea user-service si cleanup-ul final in toate cele trei baze. Foloseste exclusiv containerele si volumele temporare ale testului.

## Google

Configurati profilul `google` si credentialele private in `auth-service/.env`. Callback-ul local este `http://localhost:8083/login/oauth2/code/google`, iar redirect-ul frontend foloseste `FRONTEND_BASE_URL=http://localhost:8000`.

Variabila publica `VITE_GOOGLE_AUTH_BASE_URL` este transmisa la build-ul frontend. Schimbarea ei necesita rebuild. Secretul Google ramane exclusiv in backend.

## Testare

[Planul manual](docs/PLAN-TESTARE.md) acopera autentificarea, profilul, clientul, administrarea, cautarea, asocierile si verificarile API care nu sunt disponibile din interfata.

Dupa construirea imaginilor, din directorul general:

```powershell
python .\reverse-proxy\tests\docker-smoke.py
python .\reverse-proxy\tests\docker-smoke.py --browser
python .\reverse-proxy\tests\docker-smoke.py --alerts-only
```

Prima comanda necesita Python 3 si Docker. Varianta `--browser` necesita suplimentar Node.js, dependintele instalate cu `npm ci` in frontend si un browser compatibil Playwright; pe Windows poate fi folosit Edge instalat.

Varianta `--alerts-only` foloseste sapte containere izolate si testeaza citiri publicate prin RabbitMQ, suma orara, depasirea pragului, publicarea alertei, livrarea WebSocket prin Traefik si afisarea in browser fara refresh si fara duplicate. Foloseste un dispozitiv creat direct in baza temporara si un JWT de test semnat cu secretul temporar; profilul din frontend este simulat, astfel ca aceasta varianta nu verifica autentificarea prin auth-service sau sincronizarea din device-service. Daca testul esueaza si aveti nevoie de investigatie, `--keep-on-failure` pastreaza resursele izolate si afiseaza calea logurilor.

Testul construieste o configuratie temporara din Compose, utilizeaza porturi libere, secrete de test si retele/volume separate, apoi verifica serviciile reale. Resursele temporare sunt eliminate la final; datele de lucru nu sunt folosite. Logurile de verificare sunt pastrate in directorul temporar indicat de script. Fluxul Google extern necesita verificare manuala cu un cont autorizat.

`docker-browser.mjs` este apelat de testul Docker cu adresa si datele mediului temporar; nu este destinat rularii izolate pe baza curenta. `smoke.py` ofera alternativa cu procese Java si baze temporare si furnizeaza utilitare pentru testul Docker.

Testele unitare/integrate ale microserviciilor si testele frontend sunt documentate in README-urile acestora. Build-ul imaginilor backend omite testele.

## Depanare

| Simptom | Verificare |
| --- | --- |
| Frontend inaccesibil | Folositi portul gateway 8000 si verificati `docker compose ps` |
| Serviciu unhealthy | Inspectati logurile serviciului si configuratia bazei |
| `401` dupa configurare JWT | Verificati secretul/issuer identic, apoi login nou |
| `403` la modificari prin cookie | Verificati token-ul/header-ul CSRF si rolul |
| Profil demo fara login | Verificati existenta credentialelor in auth-service |
| Par date lipsa | Verificati numele volumului, fara a crea sau sterge alte baze |
| Google indisponibil | Verificati profilul google, credentialele si callback-ul exact |

Configuratia este destinata rularii locale. O publicare necesita HTTPS, protectia dashboard-ului si restrictionarea accesului direct la backend-uri si baze.
