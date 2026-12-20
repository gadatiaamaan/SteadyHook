/** Hands back items in order of time, and in the order of their IDs when times are equal (a binary heap). */
export class TimeQueue<T extends { id: number }> {
  private readonly entries: { time: number; item: T }[] = []

  add(time: number, item: T) {
    const entries = this.entries
    let position = entries.push({ time, item }) - 1
    while (position > 0) {
      const parent = (position - 1) >> 1
      if (!this.isBefore(position, parent)) break
      this.swap(position, parent)
      position = parent
    }
  }

  /** Removes and returns the first item, if its time has come. */
  takeDue(now: number): T | undefined {
    const entries = this.entries
    if (entries.length === 0 || entries[0].time > now) return undefined
    const first = entries[0].item
    const last = entries.pop()!
    if (entries.length > 0) {
      entries[0] = last
      this.sinkFirst()
    }
    return first
  }

  private sinkFirst() {
    let position = 0
    while (true) {
      const left = position * 2 + 1
      const right = left + 1
      let smallest = position
      if (left < this.entries.length && this.isBefore(left, smallest)) smallest = left
      if (right < this.entries.length && this.isBefore(right, smallest)) smallest = right
      if (smallest === position) return
      this.swap(position, smallest)
      position = smallest
    }
  }

  private isBefore(a: number, b: number) {
    const first = this.entries[a]
    const second = this.entries[b]
    return first.time < second.time || (first.time === second.time && first.item.id < second.item.id)
  }

  private swap(a: number, b: number) {
    const saved = this.entries[a]
    this.entries[a] = this.entries[b]
    this.entries[b] = saved
  }
}
