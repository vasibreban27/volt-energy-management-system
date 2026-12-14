# WebSocket service: alerte și răspunsuri de suport

Serviciul Java 21 / Spring Boot expune `/ws/alerts` și `/ws/support` pentru utilizatorii autentificați. Consumă `alerts.websocket.queue` și `support.websocket.queue` din RabbitMQ. Conexiunile rămân independente de serviciile care calculează consumul sau generează răspunsul AI.

## Contract

Monitoring emite pe exchange-ul direct `alerts.exchange`, routing key `overconsumption`, dupa salvarea citirii si a alertei in PostgreSQL. Evenimentul are `type=OVERCONSUMPTION`, `id`, `deviceId`, `userId`, `hourStart`, `energyKwh`, `thresholdKwh` si `createdAt`. ID-ul alertei ramane stabil la republicare. Evenimentele invalide ajung in `alerts.websocket.dlq`.

Browserul deschide `ws://localhost:8000/ws/alerts` (sau `wss://` pe HTTPS). Cookie-ul `access_token` este verificat la handshake cu acelasi secret, issuer, rol si tip de token ca in celelalte backend-uri. Doar conexiunile utilizatorului din `userId` primesc evenimentul. Originea browserului trebuie sa fie in `APP_ALLOWED_ORIGINS`.

Pentru suport, browserul deschide `ws://localhost:8000/ws/support`. Un eveniment `SUPPORT_REPLY` conține `id`, `userId`, `question`, `answer`, `source`, `status`, `createdAt` și `answeredAt`. Livrarea este limitată la conexiunile proprietarului. Răspunsurile rămân și în PostgreSQL, accesibile prin `GET /api/support/messages` după reconectare; frontend-ul deduplică după ID.

Istoricul alertelor este pastrat in baza monitoring si se citeste prin `GET /api/consumption/alerts`, astfel incat un browser deconectat poate recupera ultimele 50 de alerte la reconectare. Frontend-ul elimina duplicatele dupa `id`. In aceasta etapa serviciul WebSocket ruleaza ca o singura instanta; distribuirea conexiunilor intre mai multe instante necesita un canal de difuzare pentru fiecare instanta.

## Dezvoltare si teste

Copiati `.env.example` in `.env`, folosind credentialele brokerului de date si `JWT_SECRET`/`JWT_ISSUER` comune. Rulati `.\mvnw.cmd test` pe Windows. Testele WebSocket pornesc un server local pe port aleatoriu, verifica respingerea unei conexiuni fara JWT si livrarea catre clientul autentificat; nu necesita Docker.
