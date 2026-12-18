# Customer support service

Serviciul răspunde la întrebările frecvente prin reguli locale și trimite întrebările fără potrivire către Gemini. Regulile răspund direct la `POST /api/support/messages` cu HTTP 200. Pentru AI, același endpoint răspunde cu HTTP 202 și un mesaj `PENDING`; răspunsul final ajunge la utilizator prin `/ws/support`. Mesajele sunt păstrate în PostgreSQL și pot fi recuperate după reconectare.

Chatul client–admin folosește separat `/ws/chat`, tot cu JWT-ul din cookie. Clientul poate crea propria conversație; administratorul vede lista conversațiilor și poate răspunde în oricare dintre ele. Ambele sensuri folosesc evenimentul `chat.send` prin WebSocket, nu POST HTTP. Serverul derivă utilizatorul și rolul din JWT, validează accesul, persistă mesajul și emite `chat.message` către client și administratorii conectați. Retrimiterile cu același `clientMessageId` păstrează același ID de mesaj.

## Configurare

Copiați `.env.example` în `.env`. Folosiți aceleași valori `JWT_SECRET`, `JWT_ISSUER` și credentiale pentru brokerul de date ca în celelalte servicii. Puneți cheia obținută din Google AI Studio în `GEMINI_API_KEY` numai în acest fișier local. Modelul implicit este `gemini-3.5-flash-lite`, potrivit pentru răspunsuri scurte; îl puteți schimba prin `GEMINI_MODEL`.

Fără o cheie validă sau dacă providerul nu răspunde, întrebările fără regulă primesc un mesaj clar de indisponibilitate prin WebSocket. Întrebările și răspunsurile rămân salvate, iar regulile locale funcționează în continuare. Cheia nu ajunge în frontend.

## API și mesagerie

- `POST /api/support/messages` cu `{"question":"Cum văd istoricul de consum?"}`: răspuns `200` cu `source=RULE` și `status=ANSWERED`, sau `202` cu `status=PENDING`.
- `GET /api/support/messages`: ultimele 50 de mesaje ale utilizatorului autentificat, în ordine cronologică.
- `GET /api/support/conversations`: propria conversație pentru client sau ultimele 100 de conversații pentru administrator.
- `GET /api/support/conversations/{id}/messages`: ultimele 100 de mesaje, numai pentru clientul proprietar sau administrator.
- `/ws/chat`: `{"type":"chat.send","conversationId":"UUID sau null","clientMessageId":"UUID","body":"text"}`. Prima trimitere a clientului poate omite `conversationId`. Răspunsul este `{"type":"chat.message","message":{...}}`.
- Browserul folosește cookie-ul de acces și token-ul CSRF pentru POST. Un client API poate trimite un JWT prin `Authorization: Bearer ...`.
- Workerul salvează răspunsul AI, apoi publică un eveniment persistent în `support.events` cu routing key `support.reply`. WebSocket-service consumă `support.websocket.queue` și transmite evenimentul `SUPPORT_REPLY` doar utilizatorului cu `userId` corespunzător. ID-ul mesajului rămâne același în HTTP, DB și WebSocket; interfața deduplică după ID.

Regulile acoperă: autentificare, deconectare, înregistrare, resetarea parolei, profil, adăugarea unui dispozitiv, asocierea dispozitivului, lista dispozitivelor, istoricul de consum, pragul maxim și alertele. Sunt 11 reguli independente, cu normalizarea diacriticelor.

Providerul primește numai întrebarea, fără JWT, ID de utilizator sau istoric. Adresele de email și numerele de telefon sunt mascate înainte de trimitere. Nu introduceți în chat parole sau alte date confidențiale.

## Teste

`./mvnw.cmd test` rulează testele unitare. Testele PostgreSQL se activează prin `SUPPORT_TEST_DB_URL`, `SUPPORT_TEST_DB_USER` și `SUPPORT_TEST_DB_PASSWORD`; folosesc o bază UTF-8 separată. Sunt verificate răspunsul direct, izolarea istoricului, procesarea AI, fallback-ul și publicarea confirmată. Testul chat deschide două conexiuni WebSocket reale, client și administrator, verifică mesajele în ambele sensuri, deduplicarea la retrimitere și refuzul unui alt client. Clientul Gemini este verificat cu un server HTTP local, fără apeluri plătite. Frontend-ul are teste Playwright în `frontend/tests/support.spec.ts` și `frontend/tests/chat.spec.ts`.

Pornirea întregului stack se face ulterior prin `reverse-proxy/scripts/start.ps1`.
