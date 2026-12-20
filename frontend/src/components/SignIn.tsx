import type { FormEvent } from 'react'
import { saveApiKey } from '../api/serverApi'

export function SignIn({ onSaved }: { onSaved: () => void }) {
  function save(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    saveApiKey(String(new FormData(event.currentTarget).get('key')))
    onSaved()
  }

  return (
    <main className="sign-in">
      <form className="panel form" onSubmit={save}>
        <h1>SteadyHook</h1>
        <label>
          API key
          <input name="key" type="password" required autoComplete="current-password" aria-describedby="key-help" />
          <small id="key-help">The value of STEADYHOOK_API_KEY on the server.</small>
        </label>
        <button className="button button-main">Open dashboard</button>
      </form>
    </main>
  )
}
