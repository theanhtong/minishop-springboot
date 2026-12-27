import { useState, type ComponentProps } from 'react'
import { showError } from '../errors.ts'
import Button from './Button.tsx'

interface Props extends Omit<ComponentProps<typeof Button>, 'onClick' | 'loading' | 'type'> {
  onAction: () => Promise<void>
}

// Runs one request per click and shows its error.
export default function ActionButton({ onAction, ...props }: Props) {
  const [loading, setLoading] = useState(false)

  async function handleClick() {
    setLoading(true)
    try {
      await onAction()
    } catch (error) {
      showError(error)
    } finally {
      setLoading(false)
    }
  }

  return <Button type="button" loading={loading} onClick={handleClick} {...props} />
}
