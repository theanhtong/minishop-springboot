import { X } from 'lucide-react'
import { useEffect, useRef, type ReactNode } from 'react'

interface Props {
  title: string
  onClose: () => void
  children: ReactNode
}

export default function Modal({ title, onClose, children }: Props) {
  const ref = useRef<HTMLDialogElement>(null)

  useEffect(() => {
    const dialog = ref.current!
    dialog.showModal()
    return () => dialog.close()
  }, [])

  return (
    <dialog
      ref={ref}
      aria-label={title}
      // The Esc key closes the dialog by itself. Ignore the event when it was opened again.
      onClose={() => !ref.current?.open && onClose()}
      className="m-auto w-[calc(100%-2rem)] max-w-lg rounded-xl bg-white p-6 text-slate-700 shadow-xl backdrop:bg-slate-900/40"
    >
      <div className="mb-8 flex items-center justify-between gap-4">
        <h2 className="text-xl font-semibold">{title}</h2>
        <button
          type="button"
          aria-label="Close"
          onClick={onClose}
          className="cursor-pointer rounded-md p-1 text-slate-500 hover:bg-slate-100"
        >
          <X size={20} aria-hidden />
        </button>
      </div>
      {children}
    </dialog>
  )
}
