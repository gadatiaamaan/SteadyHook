import { useState, type FormEvent } from 'react'
import type { Api } from '../api/api'
import { Dialog } from './Dialog'

interface AddEndpointProps {
  api: Api
  onClose: () => void
  perform: (action: () => Promise<unknown>) => Promise<void>
}

export function AddEndpoint({ api, onClose, perform }: AddEndpointProps) {
  const [secret, setSecret] = useState<string>()
  const [problem, setProblem] = useState<string>()

  async function add(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const form = new FormData(event.currentTarget)
    const eventTypes = String(form.get('eventTypes')).split(',').map((type) => type.trim()).filter(Boolean)
    try {
      setProblem(undefined)
      setSecret(await api.addEndpoint({ name: String(form.get('name')), url: String(form.get('url')), eventTypes }))
      await perform(async () => {})
    } catch (error) {
      setProblem((error as Error).message)
    }
  }

  if (secret) {
    return (
      <Dialog title="Save this secret" onClose={onClose}>
        <p>The receiving app uses it to check that messages really come from you. It won't be shown again.</p>
        <code className="secret">{secret}</code>
        <button className="button button-main" onClick={onClose}>Done</button>
      </Dialog>
    )
  }

  return (
    <Dialog title="Add endpoint" onClose={onClose}>
      <form className="form" onSubmit={add}>
        <label>
          Name
          <input name="name" required maxLength={100} placeholder="Donation receipts" autoComplete="off" />
        </label>
        <label>
          Address
          <input name="url" type="url" required maxLength={2000} placeholder="https://example.org/webhooks" />
        </label>
        <label>
          Events to send
          <input name="eventTypes" required defaultValue="*" aria-describedby="event-types-help" autoComplete="off" />
          <small id="event-types-help">Separate types with commas, or use * for all of them.</small>
        </label>
        {problem && <p className="notice notice-problem" role="alert">{problem}</p>}
        <button className="button button-main">Add endpoint</button>
      </form>
    </Dialog>
  )
}
