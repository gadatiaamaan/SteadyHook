# API guide

The examples assume SteadyHook is running at `http://localhost:8080`. If you set an API key, add `-H "Authorization: Bearer YOUR_KEY"` to each request.

## Add an endpoint

```bash
curl -X POST http://localhost:8080/api/endpoints \
  -H "Content-Type: application/json" \
  -d '{"name": "Text reminders", "url": "https://example.org/webhooks", "eventTypes": ["pickup.booked", "pickup.moved"]}'
```

Use `["*"]` to receive every type. The reply includes a `secret` for checking signatures. **Save it, because it isn't shown again.**

## Send an event

```bash
curl -X POST http://localhost:8080/api/events \
  -H "Content-Type: application/json" \
  -d '{"type": "pickup.booked", "data": {"pickupId": "pickup_1001"}, "idempotencyKey": "pickup_1001-booked"}'
```

```json
{"id": 1, "duplicate": false}
```

`202 Accepted` means the event is saved and will be delivered. If you don't get a reply, send it again with the same `idempotencyKey`. A repeat returns the first event's ID and delivers nothing new.

To send up to 1,000 at once, post `{"events": [...]}` to `/api/events/batch`. Either the whole batch is accepted or none of it.

## All requests

| Request | What it does |
|---|---|
| `GET /api/endpoints` | Lists endpoints and their health |
| `POST /api/endpoints` | Adds one |
| `PATCH /api/endpoints/{id}` | Turns one off or on: `{"enabled": false}` |
| `DELETE /api/endpoints/{id}` | Deletes one, along with its deliveries |
| `POST /api/events` | Sends an event |
| `POST /api/events/batch` | Sends up to 1,000 events |
| `GET /api/deliveries` | Lists the newest 25. Filter with `status` and `endpointId`, and pass the last ID as `before` for the next page. |
| `GET /api/deliveries/{id}` | Shows one delivery, its data, and every attempt |
| `POST /api/deliveries/{id}/retry` | Sends a failed delivery again |
| `POST /api/deliveries/retry-failed` | Sends all failed deliveries again. Add `?endpointId=` for just one endpoint. |
| `GET /api/overview` | Totals, endpoint health, and deliveries per second |

Errors have a `status` and a `detail` that says what to fix.

An endpoint that's off isn't sent new events. Deliveries it already has wait until it's turned back on.

## Receiving webhooks

Your app gets a `POST` like this:

```http
webhook-id: msg_42
webhook-timestamp: 1797770000
webhook-signature: v1,(signature in base64)
content-type: application/json

{"type":"pickup.booked","timestamp":"2026-12-20T15:00:00Z","data":{"pickupId":"pickup_1001"}}
```

1. **Check the signature.** The format is [Standard Webhooks](https://www.standardwebhooks.com), which has libraries for most languages. With JavaScript:

   ```js
   import { Webhook } from 'standardwebhooks'

   const event = new Webhook(secret).verify(rawBody, request.headers)
   ```

   Use the body exactly as it arrived. Parsing it and writing it out again can change it.

2. **Ignore repeats.** Save each `webhook-id` you've handled, and skip any you've seen. Repeats are rare, but they can happen after a crash or a lost reply.

3. **Reply quickly** with any `2xx` status, and do slow work afterward. Anything else counts as a failure and is retried.

[`Receiver.java`](../receiver/Receiver.java) is a complete example that doesn't use any libraries.
