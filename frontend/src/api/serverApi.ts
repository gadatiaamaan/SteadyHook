import type { Api } from './api'
import { createBrokenEvent, createSampleEvent, type SampleEvent } from './sampleEvents'

const BATCH_SIZE = 1000
const KEY_STORAGE = 'steadyhook-api-key'

export class ApiError extends Error {
  readonly status: number

  constructor(status: number, message: string) {
    super(message)
    this.status = status
  }
}

/** Kept only until the tab closes. */
export function saveApiKey(key: string) {
  sessionStorage.setItem(KEY_STORAGE, key)
}

async function request<T>(method: string, path: string, body?: unknown): Promise<T> {
  const headers: Record<string, string> = {}
  const apiKey = sessionStorage.getItem(KEY_STORAGE)
  if (apiKey) headers.Authorization = `Bearer ${apiKey}`
  if (body !== undefined) headers['Content-Type'] = 'application/json'

  const response = await fetch(`/api${path}`, { method, headers, body: JSON.stringify(body) })
  if (!response.ok) {
    const problem = await response.json().catch(() => null)
    throw new ApiError(response.status, problem?.detail ?? `The server replied with ${response.status}`)
  }
  const text = await response.text()
  return (text ? JSON.parse(text) : undefined) as T
}

function sendBatch(events: SampleEvent[]) {
  return request<void>('POST', '/events/batch', { events })
}

export const serverApi: Api = {
  overview: () => request('GET', '/overview'),

  deliveries(status, before) {
    const query = new URLSearchParams()
    if (status) query.set('status', status)
    if (before) query.set('before', String(before))
    return request('GET', `/deliveries?${query}`)
  },

  delivery: (id) => request('GET', `/deliveries/${id}`),

  async sendEvents(count) {
    for (let start = 0; start < count; start += BATCH_SIZE) {
      const size = Math.min(BATCH_SIZE, count - start)
      await sendBatch(Array.from({ length: size }, (_, index) => createSampleEvent(start + index)))
    }
  },

  sendBrokenEvent: () => sendBatch([createBrokenEvent()]),

  async addEndpoint(endpoint) {
    const created = await request<{ secret: string }>('POST', '/endpoints', endpoint)
    return created.secret
  },

  setEndpointEnabled: (id, enabled) => request('PATCH', `/endpoints/${id}`, { enabled }),
  deleteEndpoint: (id) => request('DELETE', `/endpoints/${id}`),
  retry: (id) => request('POST', `/deliveries/${id}/retry`),
  retryAllFailed: () => request('POST', '/deliveries/retry-failed'),

  async receiver() {
    try {
      return await request('GET', '/demo/receiver')
    } catch (error) {
      if (error instanceof ApiError && error.status === 404) return null
      throw error
    }
  },

  setReceiverMode: (app, mode) => request('PUT', '/demo/receiver', { app, mode }),
}
