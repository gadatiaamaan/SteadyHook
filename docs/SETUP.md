# Setup

Everything here is free and open source.

## Run it on your computer

You need [Docker](https://www.docker.com/products/docker-desktop/) with at least 4 GB of memory.

```bash
docker compose up -d --build
```

The first build takes a few minutes. Then open http://localhost:8080.

| Address | What's there |
|---|---|
| http://localhost:8080 | Dashboard and API |
| http://localhost:3000 | Grafana, with the monitoring option below |
| http://localhost:9090 | Prometheus, with the monitoring option below |

To include Prometheus and Grafana, which use about 300 MB more memory:

```bash
docker compose --profile monitoring up -d --build
```

To stop, use `docker compose --profile monitoring down`. Add `-v` to delete all data.

## Publish the demo on Netlify

The demo is a static site, so it fits Netlify's free plan.

1. On [app.netlify.com](https://app.netlify.com), choose **Add new project**, then **Import an existing project**.
2. Choose GitHub and pick this repository.
3. Leave the build settings alone. [`netlify.toml`](../netlify.toml) already has them.
4. Choose **Deploy**.

To change the address, open **Project configuration** and choose **Change project name**.

To try the demo on your computer first:

```bash
cd frontend
npm ci
VITE_DEMO=true npm run dev
```

## Work on the code

Start PostgreSQL and Kafka, then run the server and dashboard outside Docker:

```bash
docker compose up -d postgres kafka
cd server && ./mvnw spring-boot:run        # http://localhost:8080
cd frontend && npm ci && npm run dev       # http://localhost:5173, in a second terminal
```

You need Java 21 and Node 22. This way, the practice apps aren't included.

## Settings

Set these as environment variables on the server.

| Setting | Default | What it does |
|---|---|---|
| `STEADYHOOK_API_KEY` | none | Required on every API request once set. **Always set it if others can reach the server.** |
| `STEADYHOOK_ALLOW_PRIVATE_NETWORKS` | `false` | Allows `http` addresses and private networks. Only for practice. |
| `STEADYHOOK_MAX_ATTEMPTS` | `10` | Attempts before a delivery counts as failed |
| `STEADYHOOK_FIRST_DELAY` | `5s` | Wait after the first failure. It doubles each time. |
| `STEADYHOOK_MAX_DELAY` | `6h` | The longest wait between attempts |
| `STEADYHOOK_PAUSE_AFTER_FAILURES` | `5` | Failures in a row before an endpoint is paused |
| `STEADYHOOK_PAUSE_DURATION` | `30s` | Time between checks on a paused endpoint |
| `STEADYHOOK_REQUEST_TIMEOUT` | `10s` | The longest a receiver can take to reply |
| `STEADYHOOK_LEASE` | `30s` | When to assume a server has died. At least twice the request timeout. |
| `STEADYHOOK_KEEP_EVENTS_FOR` | `30d` | How long to keep finished events |
| `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` | local PostgreSQL | Database connection |
| `KAFKA_SERVERS` | `localhost:9092` | Kafka connection |

`docker-compose.yml` uses shorter delays, so there's something to watch.

## Use it for real

Before sending to real apps:

1. Set `STEADYHOOK_API_KEY` to a long random value, such as the output of `openssl rand -hex 32`.
2. Set `STEADYHOOK_ALLOW_PRIVATE_NETWORKS` to `false`.
3. Remove the `receiver` service and the two `STEADYHOOK_DEMO` settings.
4. Change the database password, and set up backups.
5. Put it behind HTTPS, and keep `/actuator` private.
6. Remove the retry and pause settings, so the longer defaults apply.
