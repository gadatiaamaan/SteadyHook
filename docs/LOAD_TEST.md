# Speed and crash tests

Everything ran on one laptop: a quad-core 1.4 GHz Intel Core i5 with 8 GB of memory, about 4 GB of it for Docker. The two servers, Kafka, PostgreSQL, the practice apps, and the test itself all shared it, so treat these numbers as a starting point and not a limit.

## Speed

```bash
docker compose up -d --build
node scripts/load-test.mjs
```

| | Run 1 | Run 2 | Run 3 |
|---|---|---|---|
| **Burst:** 20,000 events at once, each going to 2 apps | | | |
| Events accepted per second | 2,176 | 1,351 | 2,033 |
| Messages delivered per second | 964 | 811 | 1,039 |
| Messages that arrived, out of 40,000 | 40,000 | 40,000 | 40,000 |
| Messages that arrived twice | 0 | 0 | 0 |
| **Steady:** 100 events per second for 15 seconds | | | |
| Half arrived within | 86 ms | 91 ms | 95 ms |
| 95 of 100 arrived within | 131 ms | 149 ms | 168 ms |
| 99 of 100 arrived within | 163 ms | 183 ms | 404 ms |

Steady times include the 20 ms the practice apps take to reply, and up to 50 ms before the dispatcher's next look.

## Crashes

```bash
node scripts/crash-test.mjs          # kills one of the two servers
node scripts/crash-test.mjs kafka    # kills Kafka, and starts it again after 5 seconds
```

Each test sends 10,000 events to 2 apps and kills something while the messages are going out. "Kill" means the process ends at once, with no chance to clean up.

| | Server killed | Kafka killed |
|---|---|---|
| Messages that had arrived when it was killed | 2,762 | 1,708 |
| Messages that arrived in the end, out of 20,000 | 20,000 | 20,000 |
| Missing | 0 | 0 |
| Arrived twice | 52 | 0 |

The 52 repeats are expected. The dead server had sent those messages but hadn't saved the results, so the other server sent them again. Each repeat has the same `webhook-id`, which is how the practice apps counted them.

## What the tests found

**A slow query.** The first load test delivered 448 messages per second, and the slowest 1% took over 5 seconds. Sampling the database showed one query running constantly: the one that reserves the next deliveries. It was written as `id in (select ... limit 100)`, and PostgreSQL was going through the whole waiting line for each batch. Collecting the IDs into an array first makes it look up just those rows. Speed roughly doubled, and the slowest 1% dropped to between 0.16 and 0.4 seconds.

**Slow recovery.** In the first crash test, everything arrived, but in stops and starts. Kafka waited 45 seconds before giving a dead server's share to the other one, and recovered deliveries kept going back to the dead server's share. It now waits 10 seconds, which is less than the 15-second lease used here.

**Closed connections.** Monitoring showed a few failed attempts while every app was healthy. There were two causes:
- SteadyHook could reuse a connection that the receiver had already closed. It now checks first, and a test covers it.
- The practice apps dropped connections when more than 200 were idle, sometimes at the moment one was being reused. Their limit is now higher, and the errors stopped. Other receivers may do the same, and retries cover that.

## What limits the speed now

Mostly the disk. Every step is saved to disk before it counts, which is what makes the crash results possible. If more speed were needed, these would come first:

1. **Save results in groups,** so many deliveries share one write to disk.
2. **Don't wait for the disk when a worker claims a delivery.** If a crash undid the claim, the lease would recover it, at the cost of a possible repeat.
