import { ArrowRight, Database, Mail, Send, TrendingUp, type LucideIcon } from 'lucide-react'
import { useEffect, useState, type ReactNode } from 'react'
import { getEvents, type EventType, type Events, type OrderEvent } from '../api.ts'
import Card from '../components/Card.tsx'
import Pager from '../components/Pager.tsx'
import Table from '../components/Table.tsx'
import { showError } from '../errors.ts'
import { formatDate, formatTime } from '../format.ts'

const REFRESH_INTERVAL = 2000

const TYPES: Record<EventType, string> = {
  ORDER_CREATED: 'Order created',
  ORDER_PAID: 'Order paid',
  ORDER_DELIVERED: 'Order delivered',
}

export default function AdminEventsPage() {
  const [result, setResult] = useState<Events | null>(null)
  const [page, setPage] = useState(0)

  useEffect(() => {
    let ignore = false
    const load = () =>
      getEvents(page, 10)
        .then((events) => {
          if (!ignore) setResult(events)
        })
        .catch((error: unknown) => {
          if (!ignore) showError(error)
        })
    load()
    const timer = setInterval(load, REFRESH_INTERVAL)
    return () => {
      ignore = true
      clearInterval(timer)
    }
  }, [page])

  if (!result) return null
  const { waiting, events } = result

  return (
    <>
      <Card title="How an event travels">
        <ol className="flex flex-col gap-3 lg:flex-row lg:items-center">
          <Step icon={Database} title="Outbox table" text="Saved together with the order">
            <span className={waiting > 0 ? 'text-amber-700' : ''}>{waiting} waiting</span>
          </Step>
          <Arrow />
          <Step icon={Send} title="Kafka topic" text="A job sends the events every second">
            {events.totalItems - waiting} sent
          </Step>
          <Arrow />
          <li className="flex flex-1 flex-col gap-3">
            <Consumer icon={Mail} name="email" text="emails the customer" />
            <Consumer icon={TrendingUp} name="sold-count" text="counts sold products" />
          </li>
        </ol>
      </Card>
      <Card title="Events">
        {events.items.length === 0 && <p className="text-slate-500">No events yet. Place an order first.</p>}
        {events.items.length > 0 && (
          <Table
            head={
              <>
                <th>#</th>
                <th>Event</th>
                <th>Order</th>
                <th>Saved in outbox</th>
                <th>Sent to Kafka</th>
                <th>Handled by email</th>
                <th>Handled by sold-count</th>
              </>
            }
          >
            {events.items.map((event) => (
              <tr key={event.id} className="whitespace-nowrap">
                <td className="text-slate-500">{event.id}</td>
                <td className="font-medium">{TYPES[event.type]}</td>
                <td>#{event.orderId}</td>
                <td>{formatDate(event.createdAt, 'medium')}</td>
                <td>
                  <Time value={event.sentAt} />
                </td>
                <td>
                  <Time value={event.handledBy.email} />
                </td>
                <td>
                  <SoldCount event={event} />
                </td>
              </tr>
            ))}
          </Table>
        )}
        <Pager page={page} totalPages={events.totalPages} onChange={setPage} />
      </Card>
    </>
  )
}

function Time({ value }: { value: string | null | undefined }) {
  if (!value) return <span className="rounded-full bg-amber-100 px-2.5 py-0.5 text-sm text-amber-800">Waiting</span>
  return <span className="text-emerald-700">✓ {formatTime(value)}</span>
}

// This consumer skips every other type of event.
function SoldCount({ event }: { event: OrderEvent }) {
  if (event.type !== 'ORDER_DELIVERED') return <span className="text-sm text-slate-400">Not needed</span>
  return <Time value={event.handledBy['sold-count']} />
}

interface StepProps {
  icon: LucideIcon
  title: string
  text: string
  children: ReactNode
}

function Step({ icon: Icon, title, text, children }: StepProps) {
  return (
    <li className="flex flex-1 items-center gap-3 rounded-lg bg-slate-50 p-4">
      <Icon size={24} className="shrink-0 text-emerald-600" aria-hidden />
      <div className="flex-1">
        <p className="font-medium">{title}</p>
        <p className="text-sm text-slate-500">{text}</p>
      </div>
      <p className="font-semibold whitespace-nowrap">{children}</p>
    </li>
  )
}

function Consumer({ icon: Icon, name, text }: { icon: LucideIcon; name: string; text: string }) {
  return (
    <p className="flex items-center gap-3 rounded-lg bg-slate-50 px-4 py-2 text-sm">
      <Icon size={18} className="shrink-0 text-emerald-600" aria-hidden />
      <span>
        <span className="font-medium">{name}</span> {text}
      </span>
    </p>
  )
}

function Arrow() {
  return (
    <li aria-hidden className="self-center text-slate-400">
      <ArrowRight className="rotate-90 lg:rotate-0" />
    </li>
  )
}
