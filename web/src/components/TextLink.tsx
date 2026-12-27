import { Link } from 'react-router'

export default function TextLink({ to, state, children }: { to: string; state?: unknown; children: string }) {
  return (
    <Link to={to} state={state} className="rounded-sm p-0.5 text-emerald-600 transition-colors hover:bg-emerald-100">
      {children}
    </Link>
  )
}
