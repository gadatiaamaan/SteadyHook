import { GITHUB_URL } from '../links'

const STEPS = [
  {
    title: 'Save first',
    text: 'An event is stored in PostgreSQL before the sender gets a reply. From then on, a crash can delay it but not lose it.',
  },
  {
    title: 'Share the work',
    text: 'Kafka spreads deliveries across servers. If a server dies, its unfinished deliveries go back in line and another one sends them.',
  },
  {
    title: 'Retry with patience',
    text: 'The wait doubles after each failed attempt, with some randomness so retries don’t all arrive at once.',
  },
  {
    title: 'Give broken apps room',
    text: 'After 5 failures in a row, sending pauses. One message at a time checks whether the app is back.',
  },
  {
    title: 'Prove who sent it',
    text: 'Every message is signed, and keeps the same ID on every attempt so the receiver can ignore repeats.',
  },
  {
    title: 'Keep what fails',
    text: 'If every attempt fails, the message is set aside with its full history, ready to send again.',
  },
]

export function HowItWorks() {
  return (
    <section id="how-it-works" className="how" aria-labelledby="how-heading">
      <h2 id="how-heading">How it works</h2>
      <ol>
        {STEPS.map((step) => (
          <li key={step.title}>
            <h3>{step.title}</h3>
            <p>{step.text}</p>
          </li>
        ))}
      </ol>
      <p>
        <a href={`${GITHUB_URL}/blob/main/docs/ARCHITECTURE.md`}>Read about the design</a> or{' '}
        <a href={`${GITHUB_URL}/blob/main/docs/LOAD_TEST.md`}>see the speed and crash test results</a>.
      </p>
    </section>
  )
}
