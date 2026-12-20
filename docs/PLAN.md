# Plan

What SteadyHook has to do, what it leaves out, and how to tell that it works.

## The problem

When something happens in one app, such as an order or a payment, other apps need to know. The usual way is a webhook: an HTTP request sent to an address the other app provides. Sending one is easy. Sending it *reliably* is not, because the other app may be down, slow, or broken, and the sender may crash halfway.

SteadyHook takes that job over. An app hands it an event once, and SteadyHook keeps trying until every subscriber has it.

## Promises

1. **Nothing accepted is lost.** Once the API answers `202`, the event survives a crash of any SteadyHook server or of Kafka.
2. **One broken subscriber doesn't affect the rest.** Each endpoint has its own limit on requests in progress.
3. **A struggling subscriber isn't flooded.** After repeated failures, sending pauses and a single request checks for recovery.
4. **Every outcome is visible.** Each attempt is saved with its status code, duration, and response.
5. **Receivers can trust what they get.** Every request is signed, and repeats carry the same ID so they can be ignored.

## What it does

| Area | Behavior |
|---|---|
| Endpoints | Add, pause, resume, and delete. Each has an address, the event types it wants, and a signing secret. |
| Events | Accept one or up to 1,000 at a time. An optional key makes it safe to send the same event twice. |
| Delivery | At least once, signed using the Standard Webhooks format, with a time limit on every request. |
| Retries | Exponential delays with random variation, up to a maximum number of attempts. |
| Failed deliveries | Kept for review, and can be sent again one at a time or all together. |
| Dashboard | Live totals, deliveries per second, endpoint health, and the history of each delivery. |
| Monitoring | Prometheus metrics and a ready-made Grafana dashboard. |
| Demo | Runs in the browser on Netlify, using the same rules, with no server. |

## What it leaves out

- **Accounts and billing.** It serves one team, with one API key.
- **Strict ordering.** A retry can arrive after a newer event. Receivers can compare timestamps.
- **Exactly-once delivery.** No sender can promise this over HTTP: if a reply is lost, it can't know whether the request arrived. Stable IDs let receivers ignore repeats.

## How we know it works

| Check | How |
|---|---|
| Rules such as retry delays and signatures | Unit tests |
| Delivery, retries, pausing, isolation, and recovery | Integration tests against real PostgreSQL and Kafka |
| Nothing is lost when a server is killed | `scripts/crash-test.mjs` kills one mid-run and counts what arrived |
| Speed | `scripts/load-test.mjs`, with results in [LOAD_TEST.md](LOAD_TEST.md) |
| The browser demo follows the same rules | Unit tests for the simulation |

## Cost

Everything is free and open source. The full system runs on one computer with Docker. The demo is a static site, which fits Netlify's free plan. No paid service, account, or credit card is needed.
