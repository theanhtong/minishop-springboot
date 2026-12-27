import { useEffect, useState } from 'react'
import { ApiError, getPaymentInfo, simulateTransfer, type Order, type PaymentInfo } from '../api.ts'
import { showError } from '../errors.ts'
import { formatCountdown, formatMoney } from '../format.ts'
import ActionButton from './ActionButton.tsx'
import Card from './Card.tsx'

export default function PaymentBox({ order, onPaid }: { order: Order; onPaid: () => Promise<void> }) {
  const [info, setInfo] = useState<PaymentInfo | null>(null)
  const [now, setNow] = useState(Date.now)
  const timeLeft = Date.parse(order.expiresAt!) - now

  useEffect(() => {
    getPaymentInfo(order.id)
      .then(setInfo)
      .catch((error) => {
        // 409: it was paid or expired a moment ago. The page shows that soon.
        if (!(error instanceof ApiError && error.status === 409)) showError(error)
      })
  }, [order.id])

  useEffect(() => {
    const timer = setInterval(() => setNow(Date.now()), 1000)
    return () => clearInterval(timer)
  }, [])

  if (timeLeft <= 0) {
    return (
      <Card title="Payment">
        <p>The time to pay is over. This order will be cancelled.</p>
      </Card>
    )
  }

  return (
    <Card title="Payment">
      <p className="mb-4">
        Pay <strong>{formatMoney(order.totalAmount)}</strong> within{' '}
        <strong className="tabular-nums">{formatCountdown(timeLeft)}</strong>, or the order is cancelled.
      </p>
      {info?.provider === 'SEPAY' && (
        <div className="flex flex-col items-start gap-3">
          <img src={info.qrUrl!} alt="QR code for the bank transfer" className="w-64 rounded-md" />
          <p>
            Transfer content: <strong>{info.transferContent}</strong>
          </p>
          <p className="text-sm text-slate-500">This page updates after the money arrives.</p>
        </div>
      )}
      {info?.provider === 'SIMULATOR' && (
        <>
          <ActionButton
            onAction={async () => {
              await simulateTransfer(order.id, order.totalAmount)
              await onPaid()
            }}
          >
            Pay now
          </ActionButton>
          <p className="mt-2 text-sm text-slate-500">This is a simulation. No real money moves.</p>
        </>
      )}
    </Card>
  )
}
