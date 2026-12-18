# Deploy monitoring-service pe VM-ul Azure

Serviciul rulează pe VM-ul `vm-sd-dev` (`sd-energy-breban.denmarkeast.cloudapp.azure.com`), alături de celelalte microservicii. Toate containerele comunică prin rețeaua Docker `sd-proxy`, iar din internet aplicația este accesibilă doar prin gateway-ul Traefik (HTTPS, porturile 80/443).

## Pipeline

La fiecare commit pe `main`, GitLab rulează:

1. `test`: `mvn test`;
2. `publish-image`: construiește imaginea Docker și o publică în GitLab Container Registry;
3. `deploy-azure`: pornește versiunea nouă pe VM.

Serviciul rulează în **Docker Swarm**, ca stack-ul `sd-monitoring-service` (3 replici; fiecare replică citește coada `ingest.monitoring.{{.Task.Slot}}`). Jobul de deploy copiază `deploy/azure/stack.yaml` pe VM și rulează `docker stack deploy --detach=false`, care așteaptă ca toate replicile să fie sănătoase. Actualizarea se face pe rând, câte o replică, cu revenire automată la versiunea anterioară dacă replica nouă nu pornește (`update_config`). Imaginea este descărcată din GitLab Container Registry cu tokenul temporar `CI_JOB_TOKEN`.

Variabilele `DEPLOY_HOST`, `DEPLOY_USER`, `DEPLOY_SSH_PRIVATE_KEY` (File) și `DEPLOY_SSH_KNOWN_HOSTS` (File) sunt definite o singură dată, la nivelul grupului GitLab, ca **Protected**. Ramura `main` trebuie să fie protejată, altfel jobul de deploy nu apare în pipeline.

## Configurare pe VM

Secretele stau numai pe VM, în `~/.local/share/sd/monitoring-service/.env.production` (drepturi `600`). Fișierul se creează din `deploy/azure/env.example`:

```sh
sd-init-env monitoring-service ~/env.example
```

`sd-init-env` completează valorile `REPLACE_*`: parola bazei de date este generată pentru fiecare serviciu, iar secretul JWT, parola RabbitMQ și originea publică vin din `~/.local/share/sd/shared.env`. Un fișier deja complet nu este modificat. Nu pune `.env.production` în Git.

## Verificare

```sh
docker stack services sd-monitoring-service
docker stack ps sd-monitoring-service
docker service logs --tail 100 sd-monitoring-service_monitoring-service
```

Swarm trebuie să fie activ pe VM (`docker swarm init --advertise-addr <IP privat>`), iar rețeaua `sd-proxy` este o rețea overlay `--attachable`, comună cu serviciile pornite cu Docker Compose.
