# Load balancing pentru măsurători

Serviciul consumă singur `meter.readings.queue` și distribuie citirile către `ingest.monitoring.1`, `.2` și `.3`. Replica este calculată stabil din `device_id` (`floorMod(UUID.hashCode(), 3) + 1`); toate citirile aceluiași dispozitiv ajung la aceeași coadă. La schimbarea numărului de replici se schimbă și repartizarea, deci migrarea trebuie făcută controlat.

Routerul confirmă mesajul din coada centrală numai după confirmarea publicării în coada de destinație. Mesajele invalide ajung în `meter.readings.dlq`; fiecare coadă de destinație are dead-letter exchange și `meter.ingest.dlq`. Dacă o replică monitoring nu rulează, coada ei durabilă păstrează citirile până revine. În cazul unei erori temporare de publicare, mesajul central este reintrodus în coadă. Baza monitoring rămâne unică.

Configurați `.env` din `.env.example` cu credentialele brokerului de date. `MONITORING_REPLICAS=3` trebuie să corespundă celor trei servicii monitoring din Compose. Serviciul nu folosește bază de date.

Teste: `.\mvnw.cmd test` verifică repartizarea stabilă, confirmarea înainte de ACK, DLQ și requeue. `python tests\routing_smoke.py` verifică traseul cu un broker RabbitMQ temporar disponibil pe `localhost:15678` (management API); publică 60 de citiri, verifică cele trei cozi și un mesaj invalid. Stack-ul complet se pornește ulterior prin scriptul din `reverse-proxy`.

Pentru proba locală fără reconstruirea imaginilor, `tests/full_flow_smoke.py` folosește un RabbitMQ temporar, trei procese monitoring Java pe porturile 18084–18086, routerul pe 18087 și o singură bază PostgreSQL. Trimite citiri `0,10 + 0,20 + 0,30` kWh cu prag `0,50`, verifică totalul `0,60`, o alertă și idempotenta retransmiterii. `tests/traefik_smoke.py` verifică distribuirea HTTP între cele trei procese printr-un Traefik temporar pe portul 18080. Aceste scripturi presupun mediul temporar pornit; nu modifică stack-ul de lucru.
