# Architecture

How SteadyHook delivers a message, what happens when something breaks, and why it's built this way.

## The parts

| Part | Job |
|---|---|
| **API** | Accepts events, manages endpoints, and serves the dashboard |
| **PostgreSQL** | The source of truth for every event, delivery, and attempt |
| **Dispatcher** | Decides what to send and when |
| **Kafka** | Spreads that work across servers |
| **Worker** | Sends the HTTP request and saves the result |

The API, dispatcher, and worker are in one Spring Boot program. You can run several copies, and they share the work without choosing a leader.

## The life of a delivery

```mermaid
stateDiagram-v2
    [*] --> WAITING: event accepted
    WAITING --> QUEUED: dispatcher reserves it
    QUEUED --> SENDING: worker claims it
    SENDING --> DELIVERED: 2xx reply
    SENDING --> WAITING: failed, try again later
    SENDING --> FAILED: last attempt failed
    QUEUED --> WAITING: lease ran out
    SENDING --> WAITING: lease ran out
    FAILED --> WAITING: sent again by a person
```

1. **Accept.** One transaction saves the event and a delivery for each interested endpoint. Only then does the API reply `202`.
2. **Reserve.** Every 50 ms, the dispatcher looks for endpoints with deliveries that are due. It locks the endpoint's row, checks how much room is left under its limit, marks that many deliveries `QUEUED`, and puts them on Kafka.
3. **Claim.** A worker marks the delivery `SENDING`. If that changes no row, the message was a repeat or out of date, and is ignored.
4. **Send.** The worker signs the request and sends it, with a limit on the total time.
5. **Save.** One transaction saves the attempt, the delivery's new status, and the endpoint's health.

## What happens when something breaks

Each reserved delivery has a **lease**, which is a time by which it should be finished. If the lease runs out, any server can put the delivery back in line. That one rule covers most failures:

| Failure | What happens |
|---|---|
| A server dies before replying to an event | The transaction never finished, so the sender gets an error and tries again. An idempotency key makes that safe. |
| A server dies after reserving, before Kafka gets the message | The lease runs out, and the delivery is reserved again |
| A server dies while sending | The same. The receiver may see the message twice, with the same ID. |
| Kafka is down | Events are still accepted. Deliveries wait in PostgreSQL and go out once Kafka returns. |
| Kafka repeats a message | Claiming it changes no row, so it's ignored |
| A worker freezes and comes back late | Its **dispatch number** is out of date, so its result is ignored |
| PostgreSQL is down | Nothing is accepted, so nothing is promised that can't be kept |

The dispatch number goes up every time a delivery is reserved. It works as a fencing token: only the latest holder can save a result.

## Main decisions

### Why save to PostgreSQL before Kafka?

Writing to both at once can't be made safe, because a crash between the two leaves them disagreeing. Saving to PostgreSQL first and publishing afterward is known as the **transactional outbox** pattern. Here, the deliveries table is the outbox.

### Why use Kafka at all?

PostgreSQL alone could handle this at a small scale, and that would be a reasonable choice. Kafka earns its place in two ways: it gives work to whichever servers are running and moves it when one stops, and it keeps workers from competing for rows in the database. The cost is one more system to run. Since PostgreSQL stays the source of truth, Kafka can lose everything without losing a delivery.

### Why isn't Kafka in charge of retries?

Retries can be hours away, and Kafka has no way to deliver a message later. A `next_attempt_at` column does, and it lets the dispatcher treat new and retried deliveries the same way.

### Why does a worker confirm a message before finishing it?

If workers waited for each reply, one slow receiver would hold up everything behind it in the same Kafka partition. Instead, a message is confirmed once a virtual thread has it. The lease protects the delivery from there. The number of requests in progress is limited for each endpoint and each server.

### Why a limit for each endpoint?

Without one, a receiver that takes 10 seconds to time out would slowly use up every worker. This is the **bulkhead** pattern. An integration test hangs one receiver and checks that the other still gets everything.

### When does an endpoint pause?

After 5 failures in a row. When the pause ends, one delivery goes out as a check. If it succeeds, sending resumes at full speed. If not, the pause starts again. This is the **circuit breaker** pattern.

Only signs of trouble count: no reply, a `5xx`, or a `429`. Other `4xx` replies mean the app is running but rejected that message. Otherwise, one bad message could block all the good ones.

### Why does the delay include randomness?

If a thousand deliveries fail together and all retry exactly 10 seconds later, they can knock the receiver over again. Taking away up to half of each delay, at random, spreads them out.

### Why use the database's clock?

Servers' clocks can disagree. Leases and due times all use PostgreSQL's `now()`, so every server has the same idea of the time.

## Security

- **Private networks are blocked.** Endpoint addresses come from users, so someone could try to reach an internal service through SteadyHook. The HTTP client checks every address as it connects, which also stops a domain that passes a check and then switches to a private address. Redirects aren't followed.
- **Every message is signed** with HMAC-SHA256 and the endpoint's own secret. The signature includes the time, so receivers can turn away old copies.
- **The API key** is compared in constant time, so response times give nothing away.
- **Sizes are limited:** 5 MB for each request, 64 KB for each event, and 1 KB saved from each reply.

## Known limits

- **Signing secrets are stored as plain text in PostgreSQL**, because the server needs them to sign. Protect the database, or encrypt that column, before using SteadyHook for something sensitive.
- **There's one API key** and no separate user accounts.
- **Metrics need no key.** Keep `/actuator` off the public internet.
- **Kafka runs as a single copy** in `docker-compose.yml`. If it goes down, deliveries wait until it's back.
- **The dashboard counts rows** each time it refreshes. With many millions of deliveries, it would need running totals instead.

## The browser demo

Netlify hosts static sites and short functions, so it can't run Java or Kafka. The public demo uses the same dashboard with a simulation in place of the server. It follows the same rules for limits, retries, and pausing, with its own tests. It doesn't include Kafka, PostgreSQL, or real HTTP requests. To see those, run the full system.
