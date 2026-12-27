import type { ButtonHTMLAttributes } from 'react'

interface Props extends ButtonHTMLAttributes<HTMLButtonElement> {
  loading?: boolean
  variant?: 'primary' | 'secondary' | 'danger'
}

const VARIANTS = {
  primary: 'bg-emerald-500 text-white hover:bg-emerald-600',
  secondary: 'text-emerald-600 ring-1 ring-emerald-500 ring-inset hover:bg-emerald-50',
  danger: 'text-red-600 ring-1 ring-red-400 ring-inset hover:bg-red-50',
}

export default function Button({ loading, disabled, variant = 'primary', className = '', ...props }: Props) {
  return (
    <button
      disabled={loading || disabled}
      className={`inline-flex cursor-pointer items-center justify-center gap-2 rounded-md px-4 py-1.5 font-medium transition-colors focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-emerald-500 disabled:cursor-default disabled:opacity-60 ${VARIANTS[variant]} ${className}`}
      {...props}
    />
  )
}
