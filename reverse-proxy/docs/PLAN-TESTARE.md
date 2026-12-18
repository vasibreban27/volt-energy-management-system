# Plan de testare manuala - Energy Management System

Pregatit pentru implementarea existenta la 4 noiembrie 2026.
Acesta este un plan de executat, nu un raport care declara toate cazurile trecute.
Contractele au fost verificate in cod si in documentatia OpenAPI a serviciilor pornite.

## 1. Mediul si regulile de lucru

- Frontend: <http://localhost:8000>.
- Proiectul Docker Compose: `energy-management-app`, cu opt containere.
- Foloseste aplicatia din Docker; nu este necesar sa pornesti si serviciile din IDE sau Vite.
- Testeaza conturile pe rand, cu logout intre ele, pentru consum redus de RAM.
- Pentru doua sesiuni simultane foloseste profiluri de browser distincte. Doua taburi obisnuite impart cookie-urile; ferestrele InPrivate ale aceluiasi profil pot imparti aceeasi sesiune.
- Pastreaza un administrator existent pentru recuperare. Nu il sterge si nu ii schimba rolul in testele de mai jos.
- Creeaza date cu prefixul `QA`, apoi curata numai aceste date.
- In DevTools > Network poti vedea URL-ul, metoda, corpul cererii si statusul HTTP. Validarea locala poate bloca formularul inainte de trimiterea unei cereri; validarea backend se verifica separat din Swagger.

Verificarea pornirii, din `D:\work\SD\reverse-proxy`:

```powershell
docker compose ps
```

Cele trei backend-uri, cele trei baze si frontend-ul trebuie sa fie `healthy`;
Traefik trebuie sa fie `running`. Imaginea Compose nu defineste un healthcheck separat pentru Traefik.

Pentru pornire, daca este necesar:

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\scripts\start.ps1 -NoBuild
```

## 2. Date de test

Exemplu de parola pentru conturile dedicate demonstratiei: `DemoEnergy2026!`.
Foloseste un sufix nou daca numele sau emailurile exista deja.

| Simbol | Date | Scop |
| --- | --- | --- |
| ADMIN | Administratorul existent, cu parola cunoscuta | Creare date si recuperarea rolurilor |
| A | `qa.client.a.20261104`, Ana TestA, `qa.client.a.20261104@example.com`, CLIENT | Proprietarul initial |
| B | `qa.client.b.20261104`, Bogdan TestB, `qa.client.b.20261104@example.com`, CLIENT | Reasociere si acces strain |
| ADMIN-QA | `qa.admin.20261104`, Administrator TestAdmin, `qa.admin.20261104@example.com`, ADMIN | Teste de schimbare a propriului rol si stergere |
| D-A | `QA Contor A`, descriere `Contor de test A`, adresa `Cluj, Test 1`, consum maxim `5,5` | Asociat initial lui A |
| D-B | `QA Contor B`, descriere `Contor de test B`, adresa `Cluj, Test 2`, consum maxim `3` | Asociat lui B |
| D-0 | `QA Dispozitiv liber`, consum maxim `2` | Fara utilizator |

Creeaza conturile complete prin **Adauga utilizator** din frontend, nu prin
`POST /api/users`. Acesta din urma creeaza doar profilul, fara parola in auth-service.
Interfata foloseste `POST /api/auth/admin/users`, care creeaza si credentialele.

Noteaza ID-urile din paginile de detalii: `A_ID`, `B_ID`, `ADMIN_QA_ID`,
`D_A_ID`, `D_B_ID`, `D_0_ID`. Sunt necesare pentru cererile din Swagger.
In exemplele API inlocuieste aceste simboluri cu UUID-urile reale.

## 3. Frontend - autentificare si profil

| ID | Pasi | Rezultat asteptat |
| --- | --- | --- |
| F01 | Intr-o sesiune fara autentificare deschide `/`, `/profile` si `/devices`. | Redirectionare la `/login`; datele protejate nu sunt afisate. |
| F02 | Trimite login cu campuri goale, apoi cu parola gresita pentru un cont de test. | Campurile goale sunt semnalate local; credentialele gresite produc mesaj explicit, fara acces la pagina principala. |
| F03 | Inregistreaza un CLIENT dedicat, de exemplu `qa.register.20261104`, cu date valide. | Confirmare si revenire la login; contul poate intra cu parola aleasa si are rol CLIENT. Inregistrarea nu autentifica automat. |
| F04 | Repeta inregistrarea cu emailul unui cont QA existent, dar username diferit; apoi cu username existent si email diferit. | Mesaj pentru email, respectiv username duplicat; raspuns 409. Nu apare mesajul de serviciu indisponibil. Datele introduse se pastreaza. |
| F05 | Inregistreaza o parola prea scurta sau o confirmare diferita. Foloseste si afisarea/ascunderea parolei. | Validare clara; formularul nu creeaza contul; butonul de vizibilitate nu modifica parola. |
| F06 | Autentifica A, reincarca pagina, apoi deschide `/login` si `/register`. | Sesiunea se restaureaza; paginile publice redirectioneaza utilizatorul deja conectat spre pagina principala. |
| F07 | Ca A deschide **Profilul meu** din meniu, din numele din antet si din cardul de pe pagina principala. | Se deschide `/profile`, cu datele contului A. Rolul este afisat, fara selector de rol. |
| F08 | Ca A modifica prenume, nume si email, apoi salveaza si reincarca pagina. | Confirmare; date persistente; numele din antet si din meniu se actualizeaza. |
| F09 | Ca A schimba username-ul, salveaza, fa logout si intra folosind noul username si aceeasi parola. | Login reusit pe acelasi cont. Noteaza noul username pentru restul testelor. |
| F10 | In profil foloseste emailul lui B, apoi username-ul lui B. | Mesaj specific de conflict si camp marcat; datele nu se pierd, iar profilul stocat nu este schimbat de cererea respinsa. |
| F11 | Modifica un camp, apasa **Renunta la modificari**; incearca apoi prenume gol si email invalid. | Resetarea revine la datele salvate; valorile invalide sunt respinse. |
| F12 | Repeta editarea profilului ca ADMIN-QA. | Acelasi flux de profil propriu functioneaza; schimbarea rolului nu este disponibila aici. |
| F13 | Fa logout, apoi deschide din nou o pagina protejata, inclusiv prin Back si refresh. | Utilizatorul revine la login; nu se pot reincarca date protejate. |
| F14 | Cu un cont Google deja folosit pentru test, intra prin **Continua cu Google**, apoi repeta login-ul. | Revenire in frontend cu rolul real; login-ul repetat foloseste acelasi profil, fara duplicate. OAuth se testeaza in browser. |
| F15 | Pentru contul Google, schimba username-ul din profil, apoi reintra prin Google. | Acelasi cont si aceleasi asocieri; identificarea Google este separata de username. Nu sterge profilul Google in aceasta demonstratie. |
| F16 | Anuleaza ecranul Google si revino in aplicatie. | Nu se obtine o sesiune autentificata noua; exista un mesaj clar sau posibilitatea de reluare. |

F14-F16 pot fi marcate N/A daca nu folosesti OAuth in demonstratie; noteaza motivul.

## 4. Frontend - administrare si pregatirea dispozitivelor

| ID | Pasi | Rezultat asteptat |
| --- | --- | --- |
| A01 | Ca ADMIN deschide Utilizatori si Dispozitive. | Listele tuturor resurselor se incarca; sunt disponibile creare, detalii si editare. |
| A02 | Creeaza A, B si ADMIN-QA din **Adauga utilizator**, inclusiv parola si rolul. Verifica ulterior login-ul fiecaruia. | Conturi complete, cu rolul ales si parola functionala; sesiunea administratorului care le creeaza ramane a sa. |
| A03 | In formularul de creare verifica parola scurta, confirmarea diferita si emailul/username-ul duplicat. | Validare sau conflict specific; nu se creeaza un cont suplimentar la o cerere respinsa. |
| A04 | Deschide detaliile lui B, modifica numele/emailul si salveaza. | Modificarile sunt persistente; editarea profilului nu schimba parola. |
| A05 | Schimba sortarea si pagina listei utilizatorilor; modifica numarul de inregistrari pe pagina. | Lista respecta sortarea; paginarea functioneaza, fara pierderea randurilor. Pentru paginare trebuie sa existe suficiente date. |
| A06 | Verifica un username Google lung si un rand cu rol ADMIN. | Username compact, valoare completa la hover sau in detalii; Administrator pe un singur rand. |
| A07 | Creeaza D-A, D-B si D-0. Lasa descrierea/adresa goale la D-0. | Dispozitive create initial neasociate; campurile optionale sunt acceptate. |
| A08 | Incearca nume gol, consum 0, negativ si `1,2345`. Salveaza apoi o valoare valida `2,345`. | Valorile invalide sunt blocate; valoarea valida este salvata ca 2.345 in API. Nu se inventeaza o unitate de masura. |
| A09 | Editeaza numele, descrierea, adresa si consumul unui dispozitiv QA. Reincarca detaliile. | Cele patru valori sunt persistente; editarea nu schimba asocierea. |
| A10 | Asociaza D-A lui A si D-B lui B din detaliile dispozitivelor. | Selectorul arata nume complet si email; lista dispozitivelor arata numele complet al proprietarului. |
| A11 | In selector cauta un utilizator dupa nume/email, inclusiv unul care nu apare initial. Apasa Cauta sau Enter si salveaza o asociere QA; apoi restabileste D-A la A. Schimba si numarul de rezultate pe pagina. | Cautarea include toate paginile; selectia este pastrata la filtrare si paginare. Un utilizator cu alte dispozitive ramane disponibil. |
| A12 | Verifica lista dispozitivelor si detaliile unui dispozitiv QA. | In lista nu apare UUID-ul dispozitivului sau al proprietarului; UUID-ul dispozitivului este disponibil in detalii. |
| A13 | Din detaliile lui A verifica dispozitivele asociate si urmareste legatura spre D-A. | Sunt afisate dispozitivele lui A; legaturile duc la inregistrarile corecte. |
| A14 | Deschide stergerea unui dispozitiv QA, apoi anuleaza. | Dispozitivul ramane in sistem; anularea nu trimite DELETE. Stergerea efectiva se testeaza la final. |
| A15 | Deschide stergerea unui utilizator QA, apoi anuleaza. | Contul/profilul ramane utilizabil; anularea nu trimite DELETE. |
| A16 | In lista utilizatorilor cauta dupa nume complet, username si email, inclusiv un profil de pe alta pagina. Sterge apoi cautarea. | Filtrarea se aplica in backend, revine la pagina 1 si permite revenirea la lista completa. |
| A17 | In Toate dispozitivele cauta dupa nume, descriere si adresa. Incearca o valoare fara rezultate, apoi sterge filtrul. | Sunt afisate numai rezultatele cautarii; starea fara rezultate este clara. |
| A18 | Ca ADMIN deschide Dispozitivele mele din meniu sau pagina principala. Cauta si editeaza un dispozitiv propriu. | Lista contine numai dispozitivele asociate acelui administrator. Toate dispozitivele ramane o pagina administrativa separata. |

## 5. Frontend - client si schimbarea proprietarului

Executa C01-C06 dupa A10, cand D-A apartine lui A, D-B lui B si D-0 este liber.

| ID | Pasi | Rezultat asteptat |
| --- | --- | --- |
| C01 | Intra ca A si deschide **Dispozitivele mele**. | Apare D-A; D-B si D-0 nu apar. Nu exista actiuni de creare, stergere sau asociere. |
| C02 | Deschide D-A, editeaza cele patru campuri si reincarca detaliile. | Salvare reusita si date persistente. ADMIN vede aceleasi valori dupa reimprospatare. |
| C03 | In editarea lui D-A incearca nume gol si consum invalid; anuleaza modificarile. | Validare locala; datele salvate anterior raman valabile. |
| C04 | Intra ca B si verifica lista; foloseste si un CLIENT nou, fara dispozitive. | B vede D-B; clientul fara asocieri vede starea de lista goala. |
| C05 | Ca A deschide direct `/devices/D_B_ID`, `/devices/D_B_ID/edit` si `/devices/D_0_ID`, folosind ID-urile reale. | Nu sunt afisate datele sau un formular editabil pentru un dispozitiv strain/liber. API-ul raspunde cu 404. |
| C06 | Ca A deschide `/admin/users`, `/admin/users/new` si `/admin/devices`. | Redirectionare spre pagina principala; nu apar actiuni administrative. Verificarea API se face separat in Swagger. |
| C07 | ADMIN reasociaza D-A lui B. A reimprospateaza lista si incearca URL-ul vechi; B reimprospateaza lista. | A pierde accesul la D-A; B il vede si il poate edita; profilurile nu sunt sterse. |
| C08 | Pentru un test simultan, A tine formularul D-A deschis, iar ADMIN il reasociaza lui B intr-un profil de browser separat. A incearca salvarea. | Datele dispozitivului nu sunt modificate de fostul proprietar; eroarea este explicata. Dispozitivul ramane al lui B. |
| C09 | ADMIN elimina asocierea lui D-A. | Dispozitivul ramane in sistem ca neasociat si dispare din lista lui B. |
| C10 | Refaceti asocierea D-A cu A si verificati lista/detaliile/profilul la o latime mobila din DevTools. | Formularele si navigarea sunt utilizabile; tabelele pot avea scroll in container, fara a impinge intreaga pagina in afara ecranului. |

## 6. Swagger - pregatire obligatorie

### Adrese

| Serviciu | Swagger UI direct |
| --- | --- |
| Auth | <http://localhost:8083/swagger-ui/index.html> |
| Users | <http://localhost:8081/swagger-ui/index.html> |
| Devices | <http://localhost:8082/swagger-ui/index.html> |

Foloseste consecvent `localhost` la toate cele trei. Cookie-urile sunt comune
intre porturile aceluiasi host, dar nu intre `localhost`, `users.localhost` si
`devices.localhost`. Adresele Swagger de mai sus apeleaza direct serviciile;
verificarile separate ale gateway-ului sunt in sectiunea 8.

Poti folosi sesiunea creata prin frontend in acelasi profil de browser.
Pentru login exclusiv prin Swagger, foloseste pasii urmatori.
Documentatia actuala nu defineste un buton Authorize pentru sesiune sau un
parametru CSRF; simplul Execute la POST/PUT/DELETE poate produce 403.

### Trimiterea CSRF din Swagger UI

1. Deschide Swagger Auth si asteapta incarcarea documentatiei.
2. Executa `GET /api/auth/csrf`. Browserul primeste cookie-ul `XSRF-TOKEN`.
3. In consola DevTools a paginii Swagger ruleaza codul de mai jos. Acesta configureaza doar pagina curenta, nu modifica backend-ul. Daca browserul blocheaza lipirea, citeste codul si urmeaza instructiunea afisata de browser.
4. Executa `POST /api/auth/login`, cu username si parola contului de test.
5. Executa din nou `GET /api/auth/csrf`, apoi `GET /api/auth/me` pentru a verifica rolul sesiunii.
6. In fiecare tab Swagger Users/Devices ruleaza acelasi cod dupa incarcarea UI. Cookie-urile sesiunii sunt deja comune pe `localhost`.

```javascript
window.swaggerSendCsrf = true
window.swaggerBearer = null

window.ui.getConfigs().requestInterceptor = (request) => {
  request.credentials = 'include'
  request.headers = request.headers || {}
  const writes = ['POST', 'PUT', 'PATCH', 'DELETE']
  const cookie = document.cookie
    .split('; ')
    .find((item) => item.startsWith('XSRF-TOKEN='))

  const method = (request.method || 'GET').toUpperCase()
  if (window.swaggerSendCsrf && writes.includes(method) && cookie) {
    request.headers['X-XSRF-TOKEN'] = decodeURIComponent(cookie.slice('XSRF-TOKEN='.length))
  } else {
    delete request.headers['X-XSRF-TOKEN']
  }

  if (window.swaggerBearer) {
    request.headers.Authorization = `Bearer ${window.swaggerBearer}`
  } else {
    delete request.headers.Authorization
  }
  return request
}
```

La refresh al paginii Swagger, configurarea temporara trebuie aplicata din nou.
Tokenurile JWT sunt in cookie-uri HttpOnly, nu in raspunsul JSON de login si nu
in localStorage. Nu trebuie sa generezi sau sa modifici un JWT valid.
Pentru schimbarea contului fa logout in Auth, obtine CSRF si fa login cu noul cont.
Confirma mereu identitatea cu `GET /api/auth/me`.

Exemple de corpuri valide, folosite ca baza pentru modificarile din teste:

`PUT /api/users/me`:

```json
{
  "username": "qa.client.a.20261104",
  "firstName": "Ana",
  "lastName": "TestA",
  "email": "qa.client.a.20261104@example.com"
}
```

`POST /api/devices` sau `PUT /api/devices/{id}`:

```json
{
  "name": "QA Contor A",
  "description": "Contor de test A",
  "address": "Cluj, Test 1",
  "maxConsumption": 5.5
}
```

In JSON se foloseste punct pentru zecimale. La asociere, corpul este
`{ "userId": "UUID-ul real al lui A sau B" }`.

## 7. Swagger - cazuri care verifica efectiv backend-ul

Executa S03-S12 cu A autentificat, CSRF activ si D-A asociat lui A.
Asigura-te ca D-B apartine lui B si D-0 este liber. Astfel, un 403 nu este
confundat cu lipsa tokenului CSRF.

| ID | Sesiune si cerere | Rezultat asteptat |
| --- | --- | --- |
| S01 | Fara sesiune, `GET /api/devices` si `GET /api/users/me`, dintr-un profil separat sau dupa logout. | 401. Foloseste GET pentru a nu amesteca autentificarea cu validarea CSRF. |
| S02 | Ca A, seteaza `window.swaggerBearer = 'token-invalid'`, executa un GET protejat, apoi revino la `window.swaggerBearer = null`. | 401 si pentru un header Bearer invalid; cookie-ul valid nu trebuie folosit ca fallback pentru acest header. |
| S03 | Ca A, `GET /api/devices`, fara `userId`. | 200; sunt returnate doar dispozitivele lui A, nu toate dispozitivele. |
| S04 | Ca A, `GET /api/devices?userId=B_ID`, cu UUID real. | 403; filtrul nu permite citirea dispozitivelor lui B. |
| S05 | Ca A, GET si PUT valide pe `/api/devices/D_B_ID`; repeta pentru D-0. | 404; nici citirea, nici modificarea dispozitivelor straine/libere nu sunt permise. Verifica ulterior ca valorile lor nu s-au schimbat. |
| S06 | Ca A, `POST /api/devices` cu corp valid. | 403; crearea este rezervata administratorului. |
| S07 | Ca A, `DELETE /api/devices/D_A_ID`. | 403; clientul nu isi poate sterge dispozitivul. |
| S08 | Ca A, PUT si DELETE pe `/api/devices/D_A_ID/user`, cu corp valid la PUT. | 403; clientul nu poate asocia sau elimina asocierea. |
| S09 | Ca A, `GET /api/users`, PUT pe `/api/users/A_ID` cu campurile valide si `role: "ADMIN"`, apoi DELETE pe acelasi ID. | 403 pentru toate. Profilul propriu se editeaza prin `/me`, nu prin endpoint-ul administrativ. |
| S10 | Ca A, POST valid pe `/api/auth/admin/users`, cu profil nou, `role: "ADMIN"` si parola valida. | 403; clientul nu poate crea un cont administrativ. |
| S11 | Ca A, PUT `/api/users/me`, cu toate cele patru campuri valide si campuri suplimentare `role: "ADMIN"`, `id: "B_ID"`. | 200 in contractul actual, dar ID-ul ramane A_ID si rolul CLIENT. Campurile suplimentare sunt ignorate, nu acorda privilegii. Confirma prin GET `/me` si login. |
| S12 | Ca A, PUT valid pe D-A, adaugand `userId: "B_ID"` in corpul de editare. | 200, cu datele editabile actualizate, dar `userId` ramane A_ID. Asocierea are un endpoint separat. |
| S13 | Ca A, in Swagger seteaza `window.swaggerSendCsrf = false`, executa PUT valid `/api/users/me`, apoi reactiveaza flag-ul si repeta. | Fara antet: 403 si date nemodificate. Cu antet valid: 200. Nu testa acest caz cu Bearer explicit, deoarece serviciile de resurse aplica CSRF pentru autentificarea prin cookie. |
| S14 | Ca A, modifica profilul cu email sau username deja folosit de B. | 409; cauza este specifica. Conflictele user-service pot avea mesaj fara campul `errors`; frontend-ul recunoaste si mesajul. |
| S15 | Ca A sau ADMIN-QA, PUT `/api/users/me` cu username de 2 caractere, prenume gol sau email fara `@`, pe rand. | 400; validarea backend nu poate fi ocolita prin Swagger. Username: 3-50 caractere; prenume/nume: maximum 100; email: maximum 255. |
| S16 | Ca ADMIN, POST/PUT dispozitiv cu consum 0, -1, `1.2345` sau `1000000000`, pe rand; testeaza si nume gol. | 400. Consumul trebuie sa fie pozitiv, cu maximum 9 cifre intregi si 3 zecimale; numele este obligatoriu, maximum 100 caractere. |
| S17 | Ca ADMIN, trimite descriere de peste 1000 sau adresa de peste 255 caractere; apoi trimite aceste doua campuri ca `null`. | Depasiri: 400. Valorile `null` sunt acceptate pentru campurile optionale. |
| S18 | Ca ADMIN, citeste un UUID valid dar inexistent; apoi foloseste `nu-este-uuid` ca ID. | Pentru resursa inexistenta: 404. Pentru ID malformat: 400. |
| S19 | Ca ADMIN, asociaza un dispozitiv QA unui UUID de utilizator valid dar inexistent. | 404; asocierea anterioara ramane neschimbata. Verifica prin GET. |
| S20 | Ca ADMIN, `GET /api/users?size=101`, apoi `GET /api/users?sort=id,asc`. | 400 pentru ambele. Nu presupune aceeasi limita de paginare pentru device-service; implementarea sa este diferita. |
| S21 | Ca ADMIN, apeleaza GET `/api/users/by-username` sau `/api/users/by-email`, cu parametri valizi. | 403; sunt operatii interne pentru SERVICE, nu operatii acordate rolului ADMIN. |
| S22 | Din Auth, inregistrare publica cu un username/email QA nou si camp suplimentar `role: "ADMIN"`. | Contul creat are CLIENT; campul suplimentar nu permite alegerea rolului. Include acest cont in curatarea finala. |
| S23 | Ca ADMIN, creare cont prin `/api/auth/admin/users` cu parola scurta sau `role: "SERVICE"`. | 400; nu se creeaza cont complet. Numai ADMIN/CLIENT sunt roluri de utilizator valide. |
| S24 | Ca ADMIN, creare cont QA complet valid prin `/api/auth/admin/users`, apoi login cu acel cont. | 201 la creare; login 200 cu rolul ales. Raspunsul de creare nu expune parola si nu schimba sesiunea administratorului. |
| S25 | Ca A, Auth `POST /api/auth/refresh`, apoi GET `/api/auth/me`, cu CSRF activ. | 200; sesiunea si identitatea se pastreaza. Cookie-urile sunt reinnoite, fara tokenuri JWT in JSON. |
| S26 | In doua profiluri de browser distincte, autentifica acelasi cont QA; apeleaza logout-all din unul. In celalalt executa refresh. | Logout-all: 204. Refresh in cealalta sesiune: 401. Un access JWT deja emis poate ramane valid pana la expirare; nu astepta revocare JWT instantanee. |

Pentru campurile prea lungi, modifica JSON-ul din Swagger, unde poti depasi
limitele pe care frontend-ul le opreste la tastare. Pentru parola, backend-ul
verifica si limita BCrypt de 72 de octeti UTF-8; caracterele multibyte pot depasi
aceasta limita chiar daca sunt mai putin de 72 de caractere.

## 8. Verificarea distincta a gateway-ului

Swagger direct pe 8081/8082 demonstreaza protectia din servicii. Pentru a verifica
si Traefik, executa cererile pe `localhost:8000`. Aceste probe nu au butoane in UI;
pot fi facute din consola frontend-ului autentificat, pe aceeasi origine.
Nu schimba doar portul dintr-un Swagger deschis pe alta origine: poti obtine o
eroare CORS, care nu demonstreaza o problema de autorizare.

Ca A autentificat pe <http://localhost:8000>, defineste:

```javascript
async function checkApi(method, path, body) {
  const headers = {}
  if (body !== undefined) headers['Content-Type'] = 'application/json'
  if (['POST', 'PUT', 'DELETE'].includes(method)) {
    const csrfResponse = await fetch('/api/auth/csrf', { credentials: 'include' })
    const csrf = await csrfResponse.json()
    headers[csrf.headerName] = csrf.token
  }
  const response = await fetch(path, {
    method,
    credentials: 'include',
    headers,
    body: body === undefined ? undefined : JSON.stringify(body),
  })
  return { status: response.status, body: await response.text() }
}
```

| ID | Cerere din consola frontend-ului | Rezultat asteptat |
| --- | --- | --- |
| G01 | `await checkApi('GET', '/api/users')`, ca A. | 403 prin gateway. |
| G02 | `await checkApi('POST', '/api/devices', { name: 'QA Interzis', description: null, address: null, maxConsumption: 1 })`, ca A. | 403; dispozitivul nu este creat. |
| G03 | `await checkApi('GET', '/api/devices/D_B_ID')`, cu ID real, ca A. | 404, pastrand verificarea proprietarului din device-service. |
| G04 | `await checkApi('GET', '/api/users/me')`, ca A; apoi fara sesiune. | 200 pentru A, 401 fara sesiune. |
| G05 | `await checkApi('GET', '/api/auth/authorize')`. | 404; endpoint-ul intern ForwardAuth nu este public. |
| G06 | `await fetch('/api/users', { credentials: 'include', headers: { 'X-User-Role': 'ADMIN', 'X-Forwarded-Method': 'GET', 'X-Forwarded-Uri': '/api/devices' } }).then(r => r.status)`, ca A. | 403; antetele inventate nu acorda rol ADMIN si nu ocolesc allowlist-ul. |

Pentru G04 fara sesiune, foloseste un profil separat neautentificat sau fa logout
si deschide consola paginii de login. O redirectionare vizuala din frontend nu
inlocuieste verificarea statusului raspunsului API.

## 9. Roluri, stergeri si limite cunoscute

Executa la final, numai pe datele QA:

| ID | Pasi | Rezultat asteptat |
| --- | --- | --- |
| X01 | Ca ADMIN-QA, din lista utilizatorilor editeaza propriul rol la CLIENT. | Sesiunea se reincarca, meniul admin dispare si rutele administrative nu mai sunt accesibile. Administratorul de rezerva poate restabili rolul. |
| X02 | Ca ADMIN, sterge un dispozitiv QA dupa confirmare. Reincarca lista si incearca detaliile vechi. | Dispozitivul dispare; GET ulterior ca ADMIN: 404. |
| X03 | Sterge contul unui CLIENT QA care are dispozitive asociate, apoi incearca un login nou. | Cererea este acceptata, contul este blocat, dispozitivele devin neasociate si sunt pastrate; profilul, credentialele si refresh token-urile sunt eliminate automat. |
| X04 | Ca ADMIN-QA, sterge propriul profil din lista administrativa, dupa terminarea celorlalte teste. | Revenire la login; contul nu se mai poate autentifica normal. Administratorul de rezerva ramane disponibil. |

Comportamente actuale care trebuie explicate la prezentare:

- Stergerea contului este asincrona si coordonata de auth-service. `202` inseamna cerere salvata, nu cleanup deja finalizat. Metadatele operatiei si UUID-ul blocat pentru asocieri sunt pastrate pentru siguranta reincercarilor.
- Daca verifici separat stergerea unui profil cu un dispozitiv asociat, asocierea ramane in API, iar frontend-ul poate afisa `Profil indisponibil`. Administratorul poate elimina asocierea. Acesta este un comportament cunoscut al implementarii, nu un rezultat de inventat ca succes al stergerii complete.
- Schimbarea parolei, recuperarea parolei si legarea unui cont local de Google nu au flux/API implementat pentru utilizator. Swagger nu poate testa operatii inexistente. Editarea profilului trebuie sa pastreze parola existenta.
- Nu exista masuratori de consum si grafice reale in contractul curent al dispozitivelor; se verifica valoarea maxima configurata.
- Cookie-urile de sesiune sunt HttpOnly. Reutilizarea manuala a unui refresh token vechi, testele cu JWT expirat si concurenta fina se acopera mai bine prin teste automate sau un client HTTP cu cookie jar, nu doar prin Swagger UI.

Optional, dupa testele functionale, poti opri temporar doar device-service pentru
a verifica starea de eroare din lista dispozitivelor. Un raspuns 5xx de
indisponibilitate trebuie diferentiat de 409 pentru email duplicat. Reporneste
serviciul si verifica butonul de reincarcare; acest test presupune o intrerupere
controlata a aplicatiei.

## 10. Ordine recomandata pentru prezentare si raport

Demonstratie scurta:

1. ADMIN creeaza un CLIENT complet si un dispozitiv, apoi le asociaza: A02, A07, A10.
2. CLIENT intra, vede doar dispozitivele proprii, editeaza dispozitivul si profilul: C01, C02, F08.
3. ADMIN reasociaza dispozitivul; se verifica pierderea/castigarea accesului: C07.
4. Din Swagger, CLIENT incearca operatii ADMIN si un dispozitiv strain: S05-S09.
5. Se demonstreaza rolul protejat si CSRF: S11, S13.
6. Se arata diferenta gateway/serviciu si refuzul prin Traefik: G01-G03.
7. ADMIN elimina datele QA, pastrand administratorul initial: X02-X03.

Pentru fiecare caz executat, completeaza un rand in raport:

| Data | ID caz | Cont/rol | Date sau ID-uri QA | Status HTTP real | Rezultat real / captura | Verdict |
| --- | --- | --- | --- | --- | --- | --- |
| | | | | | | NEEXECUTAT / PASS / FAIL / N/A |

La FAIL noteaza pasii, mesajul exact, statusul si rezultatul care trebuia obtinut.
Nu marca un caz de securitate drept PASS numai pentru ca butonul lipseste din UI;
trebuie verificat si refuzul cererii API. Nu include parole, cookie-uri sau tokenuri
in capturile folosite la prezentare.

## 12. Stergere distribuita si reincercari

Folositi numai conturi/dispozitive QA si pastrati un administrator de rezerva.

| Caz | Pasi | Rezultat asteptat |
| --- | --- | --- |
| D01 | Stergeti din frontend un CLIENT QA cu minimum doua dispozitive. | Mesaj de acceptare, blocare cont, lista actualizata automat. Dispozitivele raman fara proprietar; profilul dispare. |
| D02 | Incercati login si refresh cu sesiunea contului sters. | Autentificarea este refuzata; credentialele si refresh token-urile sunt eliminate la final. |
| D03 | Din Swagger auth, cititi `GET /api/auth/admin/users/{id}/deletion`. | Etapa ajunge la COMPLETED. DELETE repetat pe acelasi UUID raspunde 200, fara efecte suplimentare. |
| D04 | Opriti device-service, apoi cereti stergerea unui cont QA din frontend. | 202; cont blocat, profil pastrat pana la cleanup, etapa DEVICES cu incercari si nextAttemptAt. |
| D05 | Reporniti auth-service cu device-service inca oprit, apoi reporniti device-service. | Cererea ramane in baza si este reluata automat; finalizare fara repetarea actiunii din browser. |
| D06 | Dupa acceptarea cererii, opriti temporar user-service, apoi reporniti-l. | Worker-ul pastreaza etapa PROFILE daca apelul nu reuseste si continua dupa revenire. Gateway-ul poate raporta indisponibilitate cat timp user-service este oprit. |
| D07 | Incercati `DELETE /api/users/{id}` ca ADMIN si endpoint-ul intern device ca ADMIN. | 403; stergerea completa nu poate fi ocolita. Prefixul /internal/ prin gateway raspunde 404. |
| D08 | Incercati asocierea unui dispozitiv la UUID-ul sters, prin Swagger device. | 409; niciun dispozitiv nu ramane atasat profilului sters. |

Verificati separat in baze: zero randuri users/auth_accounts pentru UUID si zero refresh_tokens pentru vechiul cont; toate dispozitivele acelui proprietar au user_id null. account_deletions si device_owners pastreaza numai metadate tehnice/UUID-uri. Nu stergeti volumele si nu folositi conturi reale pentru aceste teste.
