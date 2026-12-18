# Deploy frontend pe VM-ul Azure

Serviciul rulează pe VM-ul `vm-sd-dev` (`sd-energy-breban.denmarkeast.cloudapp.azure.com`), alături de celelalte microservicii. Toate containerele comunică prin rețeaua Docker `sd-proxy`, iar din internet aplicația este accesibilă doar prin gateway-ul Traefik (HTTPS, porturile 80/443).

## Pipeline

La fiecare commit pe `main`, GitLab rulează:

1. `build`: `npm ci` și `npm run build`;
2. `publish-image`: construiește imaginea nginx cu `VITE_GOOGLE_AUTH_BASE_URL` setat la originea publică;
3. `deploy-azure`: pornește versiunea nouă pe VM.

Jobul de deploy copiază `deploy/azure/compose.yaml` pe VM și rulează `docker compose up -d --wait` în proiectul `sd-frontend`. Imaginea este descărcată din GitLab Container Registry cu tokenul temporar `CI_JOB_TOKEN`.

Variabilele `DEPLOY_HOST`, `DEPLOY_USER`, `DEPLOY_SSH_PRIVATE_KEY` (File) și `DEPLOY_SSH_KNOWN_HOSTS` (File) sunt definite o singură dată, la nivelul grupului GitLab, ca **Protected**. Ramura `main` trebuie să fie protejată, altfel jobul de deploy nu apare în pipeline.

## Configurare pe VM

Secretele stau numai pe VM, în `~/.local/share/sd/frontend/.env.production` (drepturi `600`). Fișierul se creează din `deploy/azure/env.example`:

```sh
sd-init-env frontend ~/env.example
```

`sd-init-env` completează valorile `REPLACE_*`: parola bazei de date este generată pentru fiecare serviciu, iar secretul JWT, parola RabbitMQ și originea publică vin din `~/.local/share/sd/shared.env`. Un fișier deja complet nu este modificat. Nu pune `.env.production` în Git.

## Verificare

```sh
cd ~/.local/share/sd/frontend
docker compose -p sd-frontend --env-file .env.production -f compose.yaml ps
docker compose -p sd-frontend --env-file .env.production -f compose.yaml logs --tail 100
```
