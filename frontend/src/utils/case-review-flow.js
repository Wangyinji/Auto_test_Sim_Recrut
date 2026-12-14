const copy = value => JSON.parse(JSON.stringify(value))
const conflict = () => Object.assign(new Error('The case changed while loading. Reload the draft.'), { status: 409 })

// Each successful stage is checkpointed. A lost response retries the exact body
// and idempotency key, including when confirmation has already locked the case.
export function createCaseReviewFlow(api, makeKey = () => crypto.randomUUID()) {
  let pending = null
  return {
    get hasPending() { return pending !== null },
    async run(input, onUpdate = () => {}) {
      if (!pending) {
        const state = copy(input)
        const steps = []
        const write = (action, body) => {
          let request
          return async () => {
            request ??= { body: copy(body()), key: makeKey() }
            const result = await api[action](request.body, request.key)
            state.revision = result.revision
            onUpdate(copy(state), action)
          }
        }
        if (state.factsChanged) {
          steps.push(write('saveDraft', () => ({ ...state.facts, revision: state.revision })))
          steps.push(async () => {
            const fresh = await api.readDraft()
            if (fresh.revision !== state.revision) throw conflict()
            state.draft = fresh
            state.facts = { professional: fresh.professional, confirmedAbsent: fresh.confirmedAbsent }
            onUpdate(copy(state), 'readDraft')
          })
        }
        if (state.confirm) steps.push(write('confirm', () => ({ revision: state.revision, confirmed: true })))
        pending = { state, steps, index: 0 }
      }
      const operation = pending
      try {
        while (operation.index < operation.steps.length) {
          await operation.steps[operation.index]()
          operation.index++
        }
        pending = null
        return copy(operation.state)
      } catch (error) {
        // A definitive rejection allows corrections. Network/server failures keep
        // the frozen operation available for an exact retry.
        if (error.status >= 400 && error.status < 500 && error.status !== 408) pending = null
        throw error
      }
    },
  }
}
