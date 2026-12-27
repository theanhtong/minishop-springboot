import type { ReactNode } from 'react'

// `head` holds <th> cells and `children` holds rows. Small screens scroll the table sideways.
export default function Table({ head, children }: { head: ReactNode; children: ReactNode }) {
  return (
    <div className="-mx-6 overflow-x-auto px-6">
      <table className="w-full text-left [&_td]:px-3 [&_td]:py-3 [&_th]:px-3 [&_th]:py-2">
        <thead className="border-b border-slate-200 text-sm whitespace-nowrap text-slate-500 [&_th]:font-medium">
          <tr>{head}</tr>
        </thead>
        <tbody className="divide-y divide-slate-200">{children}</tbody>
      </table>
    </div>
  )
}
