# SteadyHook

[![CI](https://github.com/gadatiaamaan/SteadyHook/actions/workflows/ci.yml/badge.svg)](https://github.com/gadatiaamaan/SteadyHook/actions/workflows/ci.yml)
[![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE)
![Java 21](https://img.shields.io/badge/Java-21-orange)
![Spring Boot 3.5](https://img.shields.io/badge/Spring%20Boot-3.5-6DB33F)
![Apache Kafka 3.9](https://img.shields.io/badge/Apache%20Kafka-3.9-231F20)
![PostgreSQL 17](https://img.shields.io/badge/PostgreSQL-17-336791)
![React 19](https://img.shields.io/badge/React-19-61DAFB)

**Every message arrives, even when the other app is down.**

Apps tell each other about new events by sending messages called webhooks. When the receiving app breaks, those messages are often lost. SteadyHook holds on to them and keeps trying until they arrive.

It's free and open source, so a small team or nonprofit can run it without paying for a hosted service.

**[Try the demo](https://steadyhook.netlify.app)**: send 10,000 events, break an app, and watch it recover. It's a simulation that runs in your browser. The [quick start](#quick-start) runs the real system.

![The dashboard while one app is down: its messages wait safely, and the other app keeps receiving](docs/images/dashboard.png)

| | |
|---|---|
| **The short version** | [Overview](docs/OVERVIEW.md): what it does and how it's built, in two minutes |
| **How it's designed** | [Architecture](docs/ARCHITECTURE.md): how a delivery travels, what happens in a crash, and the trade-offs |
| **Does it hold up?** | [Speed and crash tests](docs/LOAD_TEST.md): results, and how to repeat them |
| **Use it** | [Setup](docs/SETUP.md) and [API guide](docs/API.md) |
| **Why it's built this way** | [Plan](docs/PLAN.md): the problem, the promises, and what was left out |

## Highlights

- **Survives crashes.** With one of two servers killed mid-delivery, all 20,000 messages still arrived. The same was true with Kafka killed.
- **Keeps problems contained.** Each receiver has its own limit, so one that hangs can't slow down the rest.
- **Goes easy on broken apps.** After 5 failures in a row, sending pauses, and one message at a time checks for recovery.
- **Signs every message** in the [Standard Webhooks](https://www.standardwebhooks.com) format, so receivers can check it with an existing library.
- **Blocks misuse.** Endpoint addresses can't be used to reach private networks, even if a domain changes where it points.
- **Easy to watch.** A live dashboard, the history of every attempt, and a ready-made Grafana board.

## Quick start

You need [Docker](https://www.docker.com/products/docker-desktop/) with at least 4 GB of memory.

```bash
git clone https://github.com/gadatiaamaan/SteadyHook.git
cd SteadyHook
docker compose up -d --build
```

Open http://localhost:8080, send 10,000 events, and break an app while they're being delivered. Two practice apps are included, so there's nothing else to set up.

Stop it with `docker compose down`, or add `-v` to delete its data too.

## How it works

```mermaid
flowchart LR
    App[Your app] -->|event| API
    subgraph S[SteadyHook, one or more servers]
        API
        Dispatcher
        Worker
    end
    API -->|save event and deliveries| DB[(PostgreSQL)]
    DB -->|what is due| Dispatcher
    Dispatcher --> Kafka[[Kafka]]
    Kafka --> Worker
    Worker -->|signed webhook| Receivers[Receiving apps]
    Worker -->|result, or when to retry| DB
```

1. The API saves an event and one delivery for each interested endpoint, then replies.
2. The dispatcher reserves deliveries that are due, within each endpoint's limit, and puts them on Kafka.
3. A worker sends the message and saves the result. A failed delivery gets a later time, and the dispatcher picks it up again.

New events, retries, and work recovered from a crash all follow this one path. [Architecture](docs/ARCHITECTURE.md) explains it in full.

## Tests

| What | Command | Needs |
|---|---|---|
| Server, quick tests | `cd server && ./mvnw test` | Java 21 |
| Server, all tests | `cd server && ./mvnw verify` | Java 21 and Docker |
| Dashboard and demo | `cd frontend && npm ci && npm test` | Node 22 |
| Speed | `node scripts/load-test.mjs` | SteadyHook running |
| Crashes | `node scripts/crash-test.mjs` | SteadyHook running |

## What's where

| Folder | What it holds |
|---|---|
| `server` | The Spring Boot server: API, dispatcher, and workers |
| `frontend` | The React dashboard, and the simulation behind the browser demo |
| `receiver` | The practice apps, in one Java file. Also an example of how to receive webhooks. |
| `monitoring` | Prometheus and Grafana settings |
| `scripts` | Speed and crash tests |

## License

[MIT](LICENSE)
