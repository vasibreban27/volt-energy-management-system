# Energy Management System

Aplicatie distribuita pentru administrarea utilizatorilor si dispozitivelor dintr-un sistem de management al energiei. Ofera autentificare locala si Google, profil personal, gestionarea dispozitivelor proprii si o interfata de administrare cu CRUD si asocierea dispozitivelor la utilizatori.

Aceasta versiune gestioneaza datele dispozitivelor si consumul maxim configurat. Colectarea masuratorilor si monitorizarea consumului in timp real nu sunt implementate.

## Componente

Proiectul este organizat in cinci directoare alaturate. La publicarea in depozite GitLab separate, pastrati aceasta asezare local pentru ca includerile Docker Compose sa functioneze.

| Director | Responsabilitate | Documentatie |
| --- | --- | --- |
| `auth-service` | Credentiale, login local/Google, JWT, refresh si autorizare gateway | [Proiect GitLab](https://gitlab.com/ds2026_30644_breban_vasile/ds2026_30644_breban_vasile_authservice) |
| `user-service` | Profiluri, roluri, profil propriu si cautarea utilizatorilor | [Proiect GitLab](https://gitlab.com/ds2026_30644_breban_vasile/ds2026_30644_breban_vasile_userservice) |
| `device-service` | Dispozitive, cautare, acces dupa proprietar si asocieri | [Proiect GitLab](https://gitlab.com/ds2026_30644_breban_vasile/ds2026_30644_breban_vasile_deviceservice) |
| `frontend` | Interfata React pentru client si administrator | [Proiect GitLab](https://gitlab.com/ds2026_30644_breban_vasile/ds2026_30644_breban_vasile_frontend) |
| `reverse-proxy` | Traefik, orchestrare Docker, scripturi si teste integrate | [Proiect GitLab](https://gitlab.com/ds2026_30644_breban_vasile/ds2026_30644_breban_vasile_reverseproxy) |

Numele proiectului Docker Compose este `energy-management-app`. `reverse-proxy` este directorul infrastructurii si numele serviciului Traefik, nu numele intregii aplicatii.

Repository-ul general contine documentatia aplicatiei. Codul ramane in cele cinci repository-uri independente de mai sus. Directoarele componentelor sunt ignorate de Git in repository-ul general si se cloneaza separat pentru rulare locala.

## Arhitectura

```mermaid
flowchart LR
    B[Browser] -->|HTTP :8000| T[Traefik - gateway]
    T -->|Pagini si fisiere statice| F[Frontend - Nginx]
    T -->|/api/auth si OAuth2| A[Auth Service]
    T -->|/api/users| U[User Service]
    T -->|/api/devices| D[Device Service]
    T -.->|ForwardAuth pentru API| A
    A -->|Profil, username si rol curent| U
    D -->|Validare utilizator la asociere| U
    A --> AD[(Auth DB)]
    U --> UD[(User DB)]
    D --> DD[(Device DB)]
    B -->|Redirect OAuth2| G[Google OIDC]
    G -->|Callback| A
```

Frontend-ul trimite cererile API prin gateway. Traefik directioneaza cererile si foloseste ForwardAuth pentru verificarea accesului. Fiecare microserviciu aplica si propriile reguli de securitate; ascunderea unui buton in interfata nu acorda sau retrage drepturi in backend.

Serviciile comunica sincron prin HTTP REST. Fiecare detine propria baza PostgreSQL, cu migrari Flyway. Nu exista acces direct la baza altui microserviciu, chei straine intre baze sau broker de mesaje.

### Diagrama UML de deployment

Diagrama descrie instalarea locala pe Windows cu Docker Desktop: mediile de executie, cele opt containere, artefactele aplicatiei, bazele, volumele si conexiunile dintre noduri. Porturile corespund configuratiei locale din exemplele `.env`.

![UML Deployment Diagram](docs/deployment.svg)

- [Sursa draw.io](docs/deployment.drawio), editabila vizual in [diagrams.net](https://app.diagrams.net/). Deschideti fisierul prin `File > Open From > Device` sau trageti-l intr-o diagrama goala.
- [Export SVG](docs/deployment.svg) pentru documentatie si [export PNG](docs/deployment.png) pentru inserare ca imagine.
- [Varianta initiala PlantUML](docs/deployment.puml), pastrata ca alternativa cu asezare automata; exporturile de mai sus corespund variantei draw.io.

Containerele sunt medii de executie, fisierele `app.jar` sunt artefactele backend, iar `dist/` reprezinta fisierele frontend servite de Nginx si executate in browser. Sageatile indica directia initierii comunicarii, cu protocolul si portul destinatiei. Maparea `8000:80` inseamna portul 8000 pe gazda si portul 80 in container.

### Modelul distribuit de date

- User-service pastreaza profilul: UUID, username, prenume, nume, email si rol.
- Auth-service pastreaza credentialele locale sau identitatea Google, legate de UUID-ul profilului, si refresh token-urile.
- Device-service pastreaza dispozitivele si `user_id`, care poate fi null.
- Un profil poate exista fara credentiale. Pentru login este necesar si un cont activ in auth-service.
- Un dispozitiv poate apartine unui singur utilizator, iar un utilizator poate avea mai multe dispozitive, inclusiv daca are rol ADMIN.

### Tehnologii

| Nivel | Tehnologii |
| --- | --- |
| Backend | Java 21, Spring Boot 4.1.1, Maven Wrapper, Spring Security, Spring Data JPA |
| Persistenta | PostgreSQL 17, Flyway, Hibernate, MapStruct |
| Autentificare | JWT HS256, BCrypt, refresh token-uri, OAuth2/OIDC Google |
| Frontend | React 19, TypeScript 6, Vite 8, React Router 7, Material UI |
| Livrare | Docker Compose, Traefik 3.6, Nginx |
| Verificare | JUnit, Mockito, Testcontainers, Playwright, OpenAPI/Swagger |

## Roluri si functionalitati

| Actiune | CLIENT | ADMIN |
| --- | --- | --- |
| Consultare si editare profil propriu | Da | Da |
| Cautare, detalii si editare dispozitive proprii | Da | Da |
| Lista si cautare in toti utilizatorii | Nu | Da |
| Creare cont complet cu parola si rol | Nu | Da |
| Editare roluri si stergere profiluri | Nu | Da |
| CRUD pentru toate dispozitivele | Nu | Da |
| Asociere, reasociere si dezasociere | Nu | Da |

Autoritatea SERVICE este folosita intern de auth-service pentru operatii controlate asupra profilurilor. Nu este un rol care poate fi ales pentru utilizatorii aplicatiei.

## Fluxuri principale

### Inregistrare si login

La inregistrare, auth-service hash-uieste parola, creeaza profilul CLIENT prin user-service si salveaza credentialele. Daca salvarea credentialelor esueaza, incearca stergerea compensatorie a profilului. Nu exista tranzactie distribuita intre baze.

La login, username-ul identifica profilul, iar parola este verificata cu BCrypt in auth-service. Se emit cookie-uri cu access JWT si refresh token. Frontend-ul foloseste apoi profilul curent pentru a afisa navigatia potrivita.

```mermaid
sequenceDiagram
    actor U as Utilizator
    participant F as Frontend
    participant T as Traefik
    participant A as Auth Service
    participant P as User Service
    U->>F: Username si parola
    F->>T: GET /api/auth/csrf
    T->>A: Obtinere token CSRF
    A-->>F: Cookie si token CSRF
    F->>T: POST /api/auth/login + header CSRF
    T->>A: Login
    A->>P: Cautare profil dupa username
    P-->>A: Profil si rol
    A->>A: Verificare BCrypt si emitere sesiune
    A-->>F: Cookie-uri HttpOnly si profil
    F-->>U: Pagina principala
```

La expirarea access token-ului, frontend-ul incearca refresh o singura data si repeta cererea. Refresh token-ul este rotit, iar reutilizarea unui token revocat poate revoca familia sa.

### Autentificare Google

Browserul este redirectionat catre Google prin auth-service. Dupa verificarea identitatii OIDC, aplicatia gaseste sau creeaza contul Google si revine in frontend cu cookie-urile sesiunii. Username-ul generat initial poate fi schimbat, dar autentificarea continua sa foloseasca identitatea Google.

Conturile exclusiv Google nu au parola locala. Parola Gmail nu poate fi folosita in formularul aplicatiei. Nu se face asociere automata cu un cont local care are acelasi email.

### Creare cont din admin si asociere dispozitiv

Administratorul creeaza utilizatorul din interfata prin `POST /api/auth/admin/users`, care creeaza profilul si credentialele. Un simplu `POST /api/users` creeaza doar profilul.

Pentru asociere, frontend-ul cauta si selecteaza profilul. Device-service verifica utilizatorul prin user-service, apoi actualizeaza proprietarul dispozitivului. Reasocierea inlocuieste proprietarul anterior; dezasocierea pastreaza dispozitivul fara proprietar. Clientul vede automat numai dispozitivele asociate contului sau.

## Pornire din Docker

### Cerinte

- Docker Desktop pornit, cu suport pentru containere Linux.
- Docker Compose recent, cu suport pentru `include`.
- Cele cinci directoare de proiect aflate unul langa altul.
- Porturile din tabelul de mai jos disponibile.

Pentru rularea completa din Docker nu sunt necesare Java, Maven sau Node instalate pe gazda. Acestea sunt necesare doar pentru dezvoltare si testare locala in afara imaginilor.

Dupa clonarea repository-ului general, executati din directorul sau comenzile de mai jos pentru componentele care nu exista deja local. Este necesar acces la proiectele GitLab private:

```powershell
git clone https://gitlab.com/ds2026_30644_breban_vasile/ds2026_30644_breban_vasile_authservice.git auth-service
git clone https://gitlab.com/ds2026_30644_breban_vasile/ds2026_30644_breban_vasile_userservice.git user-service
git clone https://gitlab.com/ds2026_30644_breban_vasile/ds2026_30644_breban_vasile_deviceservice.git device-service
git clone https://gitlab.com/ds2026_30644_breban_vasile/ds2026_30644_breban_vasile_frontend.git frontend
git clone https://gitlab.com/ds2026_30644_breban_vasile/ds2026_30644_breban_vasile_reverseproxy.git reverse-proxy
```

### 1. Pregatirea configuratiei

Din directorul care contine cele cinci proiecte, creati fisierele lipsa, fara a suprascrie configuratia existenta:

```powershell
$projects = 'auth-service', 'user-service', 'device-service', 'reverse-proxy'
foreach ($project in $projects) {
    $destination = Join-Path $project '.env'
    if (-not (Test-Path -LiteralPath $destination)) {
        Copy-Item -LiteralPath (Join-Path $project '.env.example') -Destination $destination
    }
}
```

Completati parolele bazelor in fiecare `.env`. In user-service, `POSTGRES_USER` trebuie sa fie egal cu `DB_USERNAME`, iar `POSTGRES_PASSWORD` cu `DB_PASSWORD`. Pentru o baza deja initializata, folositi credentialele existente: schimbarea `.env` nu schimba automat parola din PostgreSQL.

Cele trei servicii trebuie sa aiba acelasi `JWT_SECRET` si acelasi `JWT_ISSUER`. La o instalare noua, generati un secret Base64 de minimum 32 bytes si copiati-l in cele trei fisiere:

```powershell
$bytes = New-Object byte[] 32
$rng = [System.Security.Cryptography.RandomNumberGenerator]::Create()
$rng.GetBytes($bytes)
$rng.Dispose()
[Convert]::ToBase64String($bytes)
```

Nu schimbati secretul unei instalari existente doar pentru a reporni aplicatia. Nu publicati `.env`, token-uri, parole sau cheia privata Google in GitLab. Fisierele `.env.example` documenteaza configuratia fara secrete.

In Docker, URL-urile bazelor folosesc `auth-db`, `user-db` si `device-db`, iar apelurile dintre aplicatii folosesc numele serviciilor. `localhost` dintr-un container desemneaza acel container.

### 2. Build si pornire

```powershell
cd reverse-proxy
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\scripts\start.ps1
```

Scriptul verifica variabilele, consistenta configuratiei JWT, creeaza retelele/volumele externe lipsa, construieste imaginile si asteapta pornirea serviciilor. `-NoBuild` poate fi folosit ulterior daca imaginile sunt deja actualizate.

Deschideti [http://localhost:8000/login](http://localhost:8000/login). Aplicatia foloseste opt containere: trei backend-uri, trei baze, frontend si Traefik. Nu trebuie pornite suplimentar aceleasi servicii din IDE.

### 3. Primul administrator

1. Inregistrati un cont local din frontend si verificati ca va puteti autentifica.
2. Din `reverse-proxy`, promovati username-ul ales:

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\scripts\promote-admin.ps1 -Username demo.student
```

3. Faceti logout si login pentru emiterea unui JWT cu rolul nou.
4. Folositi administrarea pentru crearea altor conturi complete, ADMIN sau CLIENT.

Scriptul modifica rolul unui profil existent si verifica existenta unui cont activ cu metoda de autentificare; nu seteaza o parola si nu recreeaza profilul sau dispozitivele.

Datele demonstrative din migrarile user/device nu implica automat credentiale. Exista un script SQL separat pentru credentialele demo, descris in documentatia infrastructurii, care nu ruleaza la pornire. Ghidul de mai sus functioneaza si pe baze noi, fara parole demonstrative preexistente.

### 4. Activarea Google, optional

In `auth-service/.env`, adaugati `google` la `SPRING_PROFILES_ACTIVE` si completati `GOOGLE_CLIENT_ID`, `GOOGLE_CLIENT_SECRET`. In Google Cloud configurati callback-ul `http://localhost:8083/login/oauth2/code/google`.

Pastrati `FRONTEND_BASE_URL=http://localhost:8000` si `VITE_GOOGLE_AUTH_BASE_URL=http://localhost:8083` pentru configuratia locala. Reaplicati pornirea dupa schimbari. Fara configurarea Google, login-ul local functioneaza cu profilul `dev`.

## Adrese si porturi locale

Porturile sunt configurabile prin `.env`; tabelul prezinta valorile din exemple.

| Componenta | Adresa/port pe gazda |
| --- | --- |
| Aplicatie si gateway | [http://localhost:8000](http://localhost:8000) |
| Dashboard Traefik | [http://localhost:8088/dashboard/](http://localhost:8088/dashboard/) |
| Auth-service / Swagger | [http://localhost:8083/swagger-ui/index.html](http://localhost:8083/swagger-ui/index.html) |
| User-service / Swagger | [http://localhost:8081/swagger-ui/index.html](http://localhost:8081/swagger-ui/index.html) |
| Device-service / Swagger | [http://localhost:8082/swagger-ui/index.html](http://localhost:8082/swagger-ui/index.html) |
| PostgreSQL auth | `localhost:5436` |
| PostgreSQL users | `localhost:5434` |
| PostgreSQL devices | `localhost:5435` |

Porturile Docker sunt publicate pe `127.0.0.1`. Frontend-ul Nginx nu are port publicat separat. Swagger pentru resurse este disponibil si prin `users.localhost:8000` si `devices.localhost:8000`. Cookie-urile de pe `localhost` nu se transfera automat pe aceste subdomenii.

## Retele, persistenta si securitate

Reteaua externa `sd-proxy` leaga gateway-ul, frontend-ul si backend-urile. Fiecare baza comunica cu propriul backend printr-o retea separata: `auth-data`, `user-data`, `device-data`.

Volumele persistente din configuratia exemplu sunt `sd-auth-db-data`, `user-db-data` si `device-db-data`. Pastrarea numelor permite reutilizarea datelor. Oprirea containerelor nu necesita stergerea volumelor.

Accesul foloseste cookie-uri `HttpOnly`, `SameSite=Lax`: access pe `/`, refresh pe `/api/auth`. Cookie-ul CSRF poate fi citit de JavaScript si este transmis ca `X-XSRF-TOKEN` la modificari. `COOKIE_SECURE=false` corespunde HTTP local; instalarea HTTPS necesita `true` si configurarea adreselor publice.

Gateway-ul verifica starea actuala a contului si profilului prin ForwardAuth; serviciile valideaza separat JWT-ul, rolul si, unde este cazul, proprietarul. Logout-ul revoca refresh token-uri. Un access JWT deja emis nu este revocat instantaneu la toate punctele de acces direct si poate ramane valid pana la expirare.

Configuratia livrata este pentru rulare locala. Pentru publicare sunt necesare HTTPS, configurarea adreselor/CORS/Google, protejarea dashboard-ului si restrictionarea porturilor directe ale serviciilor si bazelor.

## Operare si testare

Din `reverse-proxy`:

```powershell
docker compose ps
docker compose logs -f auth-service user-service device-service
docker compose stop
```

`docker compose down` elimina containerele si retelele gestionate de Compose, pastrand volumele externe. Nu stergeti volumele pentru a elibera memoria RAM; containerele oprite nu ruleaza procese, iar volumele pastreaza date pe disc.

| Verificare | Comanda / documentatie |
| --- | --- |
| Backend, din fiecare microserviciu | `.\mvnw.cmd test` cu Java 21 si Docker |
| Frontend, din `frontend` | `npm ci`, `npm run lint`, `npm run build`, `npm run test:e2e` |
| Integrare reala Docker, din directorul general | `python .\reverse-proxy\tests\docker-smoke.py` |
| Integrare si browser real | Aceeasi comanda cu `--browser`; necesita Node si dependintele frontend |
| Scenarii manuale frontend si Swagger | [Plan de testare](https://gitlab.com/ds2026_30644_breban_vasile/ds2026_30644_breban_vasile_reverseproxy/-/blob/main/docs/PLAN-TESTARE.md) |

Testele backend folosesc inclusiv PostgreSQL temporar prin Testcontainers. Testele Playwright din frontend simuleaza API-urile; testele Docker verifica serviciile reale pe retele si volume temporare, distincte de datele de lucru. Construirea imaginilor backend omite testele, deci build-ul nu inlocuieste rularea lor explicita.

## Limite si dezvoltari posibile

- Fara masuratori reale, istoric de consum sau notificari in timp real.
- Fara schimbare/recuperare parola sau asociere manuala cont Google/local.
- Fara stergere in cascada distribuita: stergerea profilului nu sterge automat credentialele si asocierile din celelalte baze.
- Comunicare sincrona intre servicii; unele operatii necesita user-service disponibil.
- Crearea profilului si credentialelor foloseste compensare, nu tranzactie atomica intre baze.

README-urile componentelor detaliaza API-urile, configuratia si organizarea codului pentru fiecare parte a aplicatiei.
