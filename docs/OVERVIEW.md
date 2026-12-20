# SteadyHook at a Glance

**A service that delivers messages between apps and keeps trying until they arrive, even when an app or one of its own servers goes down.**

---

## In plain terms

Apps constantly tell each other that something happened: a pickup was booked, a payment went through, a form was sent. They do it with small messages called webhooks. If the receiving app is down at that moment, the message is often gone for good, and nobody notices until something goes wrong.

Picture a food bank. A family books a pickup, and two other apps need to know: one that texts reminders, and one that plans the volunteers. If the reminder app is down for ten minutes, those families never get a text.

SteadyHook sits in between:

- **It saves every message first,** so nothing is lost if something crashes.
- **It keeps trying,** waiting longer each time, until the other app is back.
- **It keeps problems contained.** One broken app doesn't slow down the others.
- **It shows what happened.** Every attempt is recorded, and anything that still fails can be sent again with a click.

Companies pay for services that do this. SteadyHook is free, so a small team or nonprofit can run its own.

## For engineers

A **Spring Boot 3.5** service on **Java 21**, with **PostgreSQL 17** as the source of truth, **Kafka** to share work across servers, and a **React 19 + TypeScript** dashboard.

- **Transactional outbox:** events and deliveries are saved in one transaction, and published to Kafka afterward.
- **Leases and fencing tokens:** work from a dead server is picked up by another, and late results are ignored.
- **Bulkheads and circuit breakers:** each endpoint has a limit on requests in progress, and pauses after repeated failures.
- **Virtual threads:** hundreds of slow HTTP requests at once, with simple blocking code.
- **Protection against server-side request forgery,** checked as each connection is made.
- **Signed messages** in the Standard Webhooks format.

---

## A two-minute tour

| Step | What it shows |
|---|---|
| **Send 10,000 events** | 20,000 deliveries going out live |
| **Break text reminders** | Its messages wait, and the volunteer schedule keeps receiving |
| **Fix text reminders** | A check notices within seconds, and everything waiting goes out |
| **Send one bad event** | It's tried 6 times, then set aside without affecting anything else |
| **Open a failed delivery** | What was sent, every reply, and a button to send it again |

---

## Questions and answers

**How do you know nothing gets lost?**
A script kills one of the two servers in the middle of 20,000 deliveries and counts what arrives. All 20,000 did. A second run kills Kafka instead, with the same result. Both can be repeated with one command.

**Can a message arrive twice?**
Yes, rarely. If a server dies after sending but before saving the result, it can't know whether the message arrived, so the message goes out again. No system can avoid this over HTTP. Each message keeps the same ID, so receivers can ignore repeats.

**What were the hardest problems?**
- **A slow query.** The first load test managed about 450 messages per second, and the slowest 1% took over 5 seconds. PostgreSQL was going through the whole waiting line for every batch. Restructuring one query roughly doubled the speed and brought the slowest 1% under half a second.
- **Slow recovery.** In the first crash test, everything arrived, but Kafka took 45 seconds to notice the dead server, and recovered work kept going back to it. Now it takes 10.
- **Closed connections.** Monitoring showed a few failures while every app was healthy. Connections were being reused just as receivers closed them. [The test results](LOAD_TEST.md) explain both causes and the fixes.

**Why Kafka, when PostgreSQL could do it alone?**
At a small scale, PostgreSQL alone would be a reasonable choice. Kafka moves work between servers when one stops, and keeps workers from competing for the same rows. PostgreSQL is still the source of truth, so losing Kafka loses nothing. [Architecture](ARCHITECTURE.md) covers the trade-offs.

**Is the online demo the real system?**
The dashboard is real. Behind it, a simulation in the browser follows the same delivery rules, because free static hosting can't run Java or Kafka. The full system runs on any computer with Docker.

**What's next?**
Encrypted signing secrets, separate API keys for each team, and alerts when an endpoint stays down.

---

## Key facts

| | |
|---|---|
| **Stack** | Java 21, Spring Boot 3.5, Kafka 3.9, PostgreSQL 17, React 19, TypeScript, Docker, Prometheus, Grafana |
| **Tests** | 63 server tests, 16 of them against real PostgreSQL and Kafka; 10 tests for the demo |
| **Speed** | 800 to 1,000 messages per second on one 8 GB laptop. In steady traffic, 99 of 100 arrive within half a second. |
| **Cost** | Free to run and to host |
| **License** | MIT |

## Links

- **Demo:** [steadyhook.netlify.app](https://steadyhook.netlify.app)
- **Source code:** [github.com/gadatiaamaan/SteadyHook](https://github.com/gadatiaamaan/SteadyHook)
- **Design:** [ARCHITECTURE.md](ARCHITECTURE.md)
- **Test results:** [LOAD_TEST.md](LOAD_TEST.md)
- **Run it yourself:** [SETUP.md](SETUP.md)
