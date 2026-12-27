import { toast } from 'sonner'
import { ApiError } from './api.ts'

export function showError(error: unknown) {
  if (!(error instanceof ApiError)) throw error
  // A 401 already shows that the session has ended.
  if (error.status !== 401) toast.error(error.message, { id: 'error' })
}
