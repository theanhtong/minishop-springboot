import type { PaymentMethod } from './api.ts'

export const PAYMENT_METHODS: Record<PaymentMethod, string> = {
  COD: 'Cash on delivery',
  BANK_TRANSFER: 'Bank transfer',
}

export function formatMoney(amount: number): string {
  return new Intl.NumberFormat('vi-VN', { style: 'currency', currency: 'VND' }).format(amount)
}

export function formatDate(date: string, timeStyle: 'short' | 'medium' = 'short'): string {
  return new Date(date).toLocaleString('vi-VN', { dateStyle: 'short', timeStyle })
}

export function formatTime(date: string): string {
  return new Date(date).toLocaleTimeString('vi-VN')
}

export function formatCountdown(milliseconds: number): string {
  const seconds = Math.max(0, Math.ceil(milliseconds / 1000))
  return `${Math.floor(seconds / 60)}:${String(seconds % 60).padStart(2, '0')}`
}

export function onlyDigits(value: string): string {
  return value.replace(/\D/g, '')
}
