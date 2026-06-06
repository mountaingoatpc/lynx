# On-Prem Deployment (Red Hat / RHEL)

Deploy Lynx to a single on-prem server using Docker Compose or Podman Compose.

## Prerequisites

- RHEL 8/9 or compatible (Rocky, AlmaLinux)
- Docker Engine + Compose plugin **or** Podman + podman-compose
- 8 GB RAM minimum (16 GB recommended if running AI on CPU)
- Open ports (see Firewall below)

## Install Docker on RHEL

```bash
sudo dnf install -y dnf-plugins-core
sudo dnf config-manager --add-repo https://download.docker.com/linux/rhel/docker-ce.repo
sudo dnf install -y docker-ce docker-ce-cli containerd.io docker-compose-plugin
sudo systemctl enable --now docker
sudo usermod -aG docker $USER
```

## Podman Alternative

```bash
sudo dnf install -y podman podman-compose
# Use podman-compose instead of docker compose in all commands
podman-compose --env-file .env up -d
```

## Deployment Steps

1. Clone the repository on the server:

```bash
git clone <repo-url> /opt/lynx
cd /opt/lynx/deploy
```

2. Create environment file:

```bash
cp .env.example .env
```

3. Edit `.env` for production:

```bash
JWT_SECRET=<generate-a-strong-random-secret>
POSTGRES_PASSWORD=<strong-password>
MINIO_ROOT_PASSWORD=<strong-password>
PUBLIC_URL=https://lynx.internal.company
DOMAIN=lynx.internal.company
AUDIO_RETENTION_HOURS=72
```

4. Start the stack:

```bash
docker compose --env-file .env up --build -d
```

5. Verify health:

```bash
docker compose ps
curl http://localhost:8090/api/health
```

## TLS / HTTPS

For production, terminate TLS at nginx:

1. Obtain certificates (Let's Encrypt or internal CA)
2. Mount certs into nginx container — uncomment the TLS server block in `nginx/nginx.conf`
3. Update `docker-compose.yml` nginx volumes:

```yaml
volumes:
  - ./nginx/nginx.conf:/etc/nginx/conf.d/default.conf:ro
  - /etc/lynx/certs:/etc/nginx/certs:ro
```

4. Set `PUBLIC_URL=https://lynx.internal.company`

## Firewall Ports

| Port | Protocol | Service |
|---|---|---|
| 8090 | TCP | HTTP (local dev default) |
| 443 | TCP | HTTPS |
| 7880 | TCP | LiveKit signaling |
| 7881 | UDP | LiveKit RTC |
| 50000-50100 | UDP | LiveKit media (configurable in livekit.yaml) |

```bash
sudo firewall-cmd --permanent --add-port=443/tcp
sudo firewall-cmd --permanent --add-port=7880/tcp
sudo firewall-cmd --permanent --add-port=7881/udp
sudo firewall-cmd --permanent --add-port=50000-50100/udp
sudo firewall-cmd --reload
```

## GPU Profile (Optional)

If the server has an NVIDIA GPU for faster transcription:

```bash
# Install NVIDIA Container Toolkit first
docker compose --env-file .env -f docker-compose.yml -f docker-compose.gpu.yml up --build -d
```

Set in `.env`:
```
WHISPER_DEVICE=cuda
WHISPER_COMPUTE_TYPE=float16
```

## Android Client Configuration

1. Build APK: `task android:build` (on a dev machine with Android SDK)
2. Distribute `app-debug.apk` or signed release APK to devices
3. On login screen, set Server URL to your on-prem address: `https://lynx.internal.company`
4. For emulator testing against host machine: `http://10.0.2.2`

Ensure Android devices can reach the server on ports 443 (API) and LiveKit UDP range.

## Backups

### PostgreSQL

```bash
docker compose exec postgres pg_dump -U postgres lynx > lynx_backup_$(date +%F).sql
```

### MinIO (audio objects)

```bash
docker compose exec minio mc mirror local/lynx-audio /backup/lynx-audio
```

Schedule both via cron. Transcripts in Postgres survive audio expiry — backup Postgres for long-term retention.

## Upgrades

```bash
cd /opt/lynx
git pull
cd deploy
docker compose --env-file .env up --build -d
```

Schema migrations run automatically on API container startup (`deploy_tables.py`).

## Troubleshooting

| Issue | Fix |
|---|---|
| LiveKit no audio | Check UDP ports 7881 and 50000-50100 open; review `livekit.yaml` |
| AI slow | Use GPU profile or smaller `WHISPER_MODEL=tiny` |
| Android can't connect | Verify TLS cert trusted on device; check cleartext blocked for HTTP |
| Audio expired early | Check `AUDIO_RETENTION_HOURS`; retention worker logs |

## Resource Sizing

| Component | CPU | RAM | Disk |
|---|---|---|---|
| API + Postgres + Redis | 2 cores | 2 GB | 10 GB |
| MinIO | 1 core | 1 GB | 50+ GB (audio) |
| LiveKit | 2 cores | 1 GB | — |
| AI (CPU, small model) | 4 cores | 4 GB | 2 GB |
| AI (GPU) | 2 cores + GPU | 8 GB | 2 GB |
