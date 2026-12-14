# Frontend - Energy Management System

Interfata web a aplicatiei, construita cu React si TypeScript. Permite autentificarea locala sau Google, editarea profilului, vizualizarea dispozitivelor si a consumului propriu si administrarea utilizatorilor si dispozitivelor.

In configuratia Docker, aplicatia este compilata cu Vite, servita de Nginx si accesata prin Traefik la [http://localhost:8000](http://localhost:8000).

## Tehnologii

React 19, TypeScript 6, Vite 8, React Router 7, Material UI, CSS si fontul Manrope. ESLint verifica stilul codului, iar Playwright testeaza fluxurile in browser pe desktop si mobil.

## Functionalitati si roluri

| Functionalitate | CLIENT | ADMIN |
| --- | --- | --- |
| Login local, Google si logout | Da | Da |
| Profil propriu: username, prenume, nume, email | Da | Da |
| Lista, cautare, detalii si editare dispozitive proprii | Da | Da |
| Istoric consum orar pentru un dispozitiv si o zi aleasa | Da | Da |
| Alerte de consum in timp real | Da | Da |
| Intrebari de suport cu reguli directe si raspunsuri AI prin WebSocket | Da | Da |
| Chat client–admin in ambele sensuri prin WebSocket | Da | Da |
| Lista si cautare in toate profilurile | Nu | Da |
| Creare cont complet cu parola si rol | Nu | Da |
| Editare si stergere profiluri | Nu | Da |
| CRUD pentru toate dispozitivele | Nu | Da |
| Asociere, reasociere si dezasociere dispozitive | Nu | Da |

Administratorul are separat pagina cu dispozitivele proprii si pagina cu toate dispozitivele. Selectorul de asociere afiseaza numele complet si emailul utilizatorilor, permite cautare si paginare si include utilizatori care detin deja alte dispozitive.

Listele folosesc cautare pe server: butonul de cautare sau Enter trimite filtrul catre API, reseteaza pagina la inceput si cauta in toate rezultatele. Sortarea si paginarea se aplica impreuna cu filtrul. ID-urile tehnice ale dispozitivelor sunt afisate in detalii, fara a incarca lista principala.

## Organizarea codului

```text
src/
  api/                      # HTTP, CSRF, refresh si erori comune
  components/
    common/                 # Cautare, paginare, stari si actiuni comune
    layout/                 # Header, sidebar si layout autentificat
  features/
    auth/                   # API auth, sesiune, validare, pagini si componente
    users/                  # API, tipuri, formulare, selector si pagini de utilizatori
    devices/                # API, tipuri, formulare, carduri, tabele si pagini
    consumption/            # API, grafic orar si pagina istoricului de consum
    alerts/                 # Notificari WebSocket si istoric de alerte
    support/                # Interfata de suport si raspunsuri WebSocket
  hooks/                    # Incarcare resurse si mutatii reutilizabile
  pages/                    # Pagina principala
  routes/                   # Rute publice, autentificate si administrative
  styles/                   # Stiluri comune pentru administrare
```

In fiecare functionalitate, `pages` coordoneaza incarcarea datelor si actiunile, iar `components` contine elementele de interfata reutilizabile. Fisierele `*Api.ts`, `types.ts` si `validation.ts` separa comunicarea HTTP, contractele TypeScript si validarea formularelor.

`useApiResource` gestioneaza incarcarea, reincarcarea si anularea cererilor. `useMutation` gestioneaza actiunile care modifica date. Erorile sunt prezentate in formular sau pagina, folosind informatiile primite de la backend.

## Rute

| Ruta | Continut | Acces |
| --- | --- | --- |
| `/login`, `/register` | Autentificare si inregistrare | Public |
| `/auth/google/callback` | Finalizarea autentificarii Google | Callback |
| `/` | Pagina principala | Autentificat |
| `/profile` | Profilul propriu | ADMIN, CLIENT |
| `/devices` | Dispozitivele proprii | ADMIN, CLIENT |
| `/devices/:deviceId` | Detalii dispozitiv propriu | ADMIN, CLIENT |
| `/devices/:deviceId/edit` | Editare dispozitiv propriu | ADMIN, CLIENT |
| `/consumption` | Consum orar pe dispozitiv si zi | ADMIN, CLIENT |
| `/support` | Intrebari de suport si istoric | ADMIN, CLIENT |
| `/chat` | Chat cu administratorul sau conversatiile clientilor | ADMIN, CLIENT |
| `/admin/users`, `/admin/users/new` | Lista si creare cont | ADMIN |
| `/admin/users/:userId`, `/admin/users/:userId/edit` | Detalii si editare profil | ADMIN |
| `/admin/devices`, `/admin/devices/new` | Lista completa si creare dispozitiv | ADMIN |
| `/admin/devices/:deviceId`, `/admin/devices/:deviceId/edit` | Detalii, asociere si editare | ADMIN |

Protectiile de ruta adapteaza interfata rolului curent. Autorizarea efectiva este verificata si de gateway si microservicii.

## Comunicarea cu backend-ul

- `/api/auth`: login, register, sesiune, refresh, logout si crearea conturilor din admin.
- `/api/users`: profil propriu si administrarea profilurilor.
- `/api/devices`: dispozitive proprii, administrare si asocieri.
- `/api/consumption/daily`: cele 24 de ore UTC ale zilei selectate, pentru un dispozitiv asociat contului.
- `/api/consumption/alerts`, `/ws/alerts`: istoricul si evenimentele de depasire a pragului.
- `/api/support/messages`, `/ws/support`: raspuns imediat pentru reguli si raspuns asincron AI.
- `/api/support/conversations`, `/ws/chat`: istoric si mesaje client–admin in timp real.

Pagina de consum incarca toate dispozitivele proprii, permite alegerea unuia si a unei zile din calendar, apoi afiseaza graficul, totalul inregistrat si valorile exacte. O ora fara masuratori apare separat de o valoare masurata de zero. Istoricul depinde de sincronizarea dispozitivului in monitoring-service si de masuratorile trimise de simulator.

`httpClient.ts` trimite cookie-urile folosind `credentials: include`, gestioneaza timeout-ul si obtine token-ul CSRF pentru modificari. `authenticatedRequest.ts` poate face un refresh si o singura reincercare a cererii; refresh-urile simultane sunt reunite.

Access token-ul si refresh token-ul sunt in cookie-uri HttpOnly, nu in localStorage. La pornire, frontend-ul restaureaza sesiunea prin API. Salvarea profilului reincarca datele sesiunii pentru a actualiza numele din interfata.

Login-ul local foloseste username si parola aplicatiei. Un cont exclusiv Google continua sa foloseasca Google chiar daca username-ul este modificat; parola Gmail nu este o parola locala.

## Stergerea utilizatorilor

Confirmarea trimite `DELETE /api/auth/admin/users/{id}`. Raspunsul `202` confirma inregistrarea operatiei, nu finalizarea imediata. Contul este blocat, dispozitivele sunt dezasociate si pastrate, iar profilul si credentialele sunt eliminate de worker-ul backend.

Lista administrativa citeste `GET /api/auth/admin/user-deletions`, marcheaza profilurile in curs de stergere si se actualizeaza la 5 secunde cat timp exista operatii active. Daca o dependenta nu raspunde, interfata indica reincercarea automata. Worker-ul continua si dupa inchiderea paginii sau stergerea contului administratorului care a initiat operatia.

## Pornire in Docker

Configuratia completa si pregatirea `.env` sunt in [README-ul general](https://gitlab.com/ds2026_30644_breban_vasile/ds2026_30644_breban_vasile_assignment1). Din `reverse-proxy`:

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\scripts\start.ps1
```

Imaginea foloseste Node 22 pentru build si Nginx pentru livrarea fisierelor din `dist`. Nginx gestioneaza rutele SPA, inclusiv accesul direct la pagini precum `/profile`. Endpoint-ul intern `/health` este folosit de Docker.

Frontend-ul nu publica un port separat in Compose. Accesul se face prin gateway pe portul 8000. Schimbarea unei variabile Vite necesita recompilare, deoarece valorile sunt incluse la build.

## Dezvoltare locala

Necesita Node.js 22 si npm. Din folderul `frontend`:

```powershell
npm ci
if (-not (Test-Path -LiteralPath .env.local)) {
    Copy-Item -LiteralPath .env.example -Destination .env.local
}
npm run dev
```

Copiati exemplul doar daca `.env.local` nu exista. Vite porneste implicit pe [http://localhost:5173](http://localhost:5173), cu API-urile din Docker disponibile prin gateway.

| Variabila | Utilizare |
| --- | --- |
| `API_PROXY_TARGET` | Tinta proxy Vite; exemplu `http://localhost:8000` |
| `AUTH_PROXY_TARGET`, `USER_PROXY_TARGET`, `DEVICE_PROXY_TARGET` | Suprascrieri optionale pentru depanarea unui serviciu direct |
| `VITE_API_BASE_URL` | Gol pentru API pe aceeasi origine, prin Vite sau Traefik |
| `VITE_GOOGLE_AUTH_BASE_URL` | Originea publica folosita pentru redirect Google; local `http://localhost:8083` |

Variabilele cu prefix `VITE_` sunt publice in aplicatia compilata. Nu se pun aici JWT_SECRET, parole de baza de date sau GOOGLE_CLIENT_SECRET. Configurarea Google se face in auth-service; Vite gestioneaza numai adresa de pornire a fluxului.

Pentru testarea Google cu frontend-ul Vite, configurati `FRONTEND_BASE_URL=http://localhost:5173` in auth-service si reaplicati configuratia serviciului. Cu valoarea Docker `http://localhost:8000`, autentificarea revine la frontend-ul servit de gateway.

## Verificare

```powershell
npm run lint
npm run build
npx playwright install chromium
npm run test:e2e
```

Ca alternativa la descarcarea Chromium, pe Windows se poate folosi Edge instalat:

```powershell
$env:PLAYWRIGHT_CHANNEL = 'msedge'
$env:PLAYWRIGHT_PREVIEW = 'true'
npm run build
npm run test:e2e
```

`PLAYWRIGHT_PREVIEW=true` ruleaza testele pe build-ul servit de Vite Preview, pe portul 5173. Implicit, Playwright porneste serverul de dezvoltare. Testele acopera scenarii desktop si mobil, folosind raspunsuri API simulate pentru auth, profil, client si admin.

Integrarea cu backend-ul real se testeaza separat, prin [testele Docker](https://gitlab.com/ds2026_30644_breban_vasile/ds2026_30644_breban_vasile_reverseproxy/-/blob/main/README.md#testare) si [planul manual](https://gitlab.com/ds2026_30644_breban_vasile/ds2026_30644_breban_vasile_reverseproxy/-/blob/main/docs/PLAN-TESTARE.md).

## Limite ale versiunii curente

Nu exista pagina pentru schimbarea/recuperarea parolei sau legarea contului Google de o parola locala. Graficul istoric afiseaza masuratorile sintetice primite de monitoring-service pentru dispozitivele accesibile utilizatorului; nu exista monitorizare in timp real sau integrare cu un contor fizic.
