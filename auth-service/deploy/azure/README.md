# Deploy auth-service pe un VM Azure

Acest deploy porneste numai `auth-service` si PostgreSQL. Endpointul de health poate fi verificat, dar inregistrarea si autentificarea completa cer si `user-service`; stergerea completa cere `device-service`. Aplicatia nu este expusa public pana cand gateway-ul si HTTPS sunt configurate.

## 1. Creeaza VM-ul

In Azure Portal, foloseste abonamentul **Azure for Students** si un resource group separat, de exemplu `rg-sd-dev`. Alege Ubuntu Server 24.04 LTS pe arhitectura x86-64, o regiune disponibila si un VM `Standard_B1ms` (2 GiB RAM) pentru aceasta prima etapa. Alege un disc OS Standard SSD de cel putin 32 GiB si autentificare prin cheie SSH. Permite inbound numai SSH (22); nu deschide 8083 sau 5432. Noteaza IP-ul public si utilizatorul SSH. Verifica estimarea afisata de Azure inainte de a crea VM-ul. `B1ms` nu este in lista de VM-uri gratuite pentru studenti; VM-ul, discul si IP-ul pot consuma credit.

Configureaza un buget si alerte in Cost Management. Alerta de buget informeaza despre cost; nu opreste automat VM-ul. Cand nu il folosesti, opreste-l din Azure Portal si verifica starea **Stopped (Deallocated)**. Discul si unele resurse de retea pot continua sa coste.

## 2. Instaleaza Docker pe VM

Din calculatorul local, copiaza `bootstrap-ubuntu.sh` si `env.example` pe VM. Inlocuieste `<IP>` si `<USER>`:

```powershell
scp .\deploy\azure\bootstrap-ubuntu.sh .\deploy\azure\env.example <USER>@<IP>:~
ssh <USER>@<IP>
sudo sh ~/bootstrap-ubuntu.sh <USER>
exit
ssh <USER>@<IP>
docker compose version
```

Scriptul instaleaza Docker Engine si Compose din repository-ul oficial Docker si adauga utilizatorul SSH in grupul `docker`. Reconectarea aplica noul grup. Membrii grupului `docker` pot administra hostul; foloseste VM-ul doar pentru acest proiect.

## 3. Configureaza mediul pe VM

In sesiunea SSH:

```sh
cp ~/env.example ~/.local/share/sd/auth-service/.env.production
chmod 600 ~/.local/share/sd/auth-service/.env.production
openssl rand -hex 24
openssl rand -base64 48
nano ~/.local/share/sd/auth-service/.env.production
```

Pune primul rezultat la `DB_PASSWORD` si al doilea la `JWT_SECRET`. Pastreaza secretul JWT: celelalte backend-uri vor folosi aceeasi valoare. Valorile `https://example.invalid` sunt intentionat inactive pana la configurarea gateway-ului si a domeniului public. Nu pune `.env.production` in Git.

## 4. Configureaza variabilele GitLab

In proiectul AuthService: **Settings > CI/CD > Variables**. Configureaza:

| Variabila | Tip | Valoare |
| --- | --- | --- |
| `DEPLOY_HOST` | Variable | IP-ul sau DNS-ul VM-ului |
| `DEPLOY_USER` | Variable | utilizatorul SSH, de exemplu `azureuser` |
| `DEPLOY_SSH_PRIVATE_KEY` | File | cheia privata SSH pentru VM, cu newline final |
| `DEPLOY_SSH_KNOWN_HOSTS` | File | cheia publica de host a VM-ului, verificata din VM sau printr-un canal de incredere |

Protejeaza ramura `main` si marcheaza variabilele ca **Protected**. Cheia privata si `known_hosts` sunt variabile de tip **File**. Nu genera `known_hosts` prin `ssh-keyscan` in jobul CI. Dupa setarea variabilelor, urmatorul commit pe `main` ruleaza `test`, `publish-image`, apoi `deploy-azure`.

Jobul foloseste tokenul temporar `CI_JOB_TOKEN` pentru a descarca imaginea privata din GitLab Container Registry. Copiaza doar fisierul Compose pe VM; parolele raman in `.env.production` pe VM.

## 5. Verifica deployul

Pe VM:

```sh
cd ~/.local/share/sd/auth-service
docker compose --env-file .env.production -f compose.yaml ps
curl -fsS http://127.0.0.1:8083/actuator/health
```

Sau de pe calculatorul local, prin tunel SSH:

```powershell
ssh -L 8083:127.0.0.1:8083 <USER>@<IP>
```

In alt terminal: `curl.exe http://127.0.0.1:8083/actuator/health`. Raspunsul asteptat este `{"status":"UP"}`. Endpointul nu este accesibil direct din internet.

Pentru extinderea la restul proiectului, adauga `user-service`, `device-service` si gateway-ul in reteaua Docker `sd-proxy`, apoi configureaza o origine publica HTTPS, `FRONTEND_BASE_URL`, `CORS_ALLOWED_ORIGINS` si `COOKIE_SECURE=true`.
