import {
  BatteryCharging,
  Cable,
  HardDrive,
  Headphones,
  Keyboard,
  Laptop,
  MemoryStick,
  Monitor,
  Mouse,
  Package,
  Plug,
  Speaker,
  Webcam,
  type LucideIcon,
} from 'lucide-react'

// The first match wins: a "cáp sạc" is a cable, not a charger.
const ICONS: [string, LucideIcon][] = [
  ['chuột', Mouse],
  ['bàn phím', Keyboard],
  ['tai nghe', Headphones],
  ['loa', Speaker],
  ['cáp', Cable],
  ['màn hình', Monitor],
  ['pin', BatteryCharging],
  ['sạc', Plug],
  ['thẻ nhớ', MemoryStick],
  ['ổ cứng', HardDrive],
  ['laptop', Laptop],
  ['webcam', Webcam],
]

export default function ProductIcon({ name, size = 40 }: { name: string; size?: number }) {
  const text = name.normalize('NFC').toLowerCase()
  const Icon = ICONS.find(([word]) => text.includes(word))?.[1] ?? Package
  return <Icon size={size} strokeWidth={1.5} className="shrink-0 text-emerald-600" aria-hidden />
}
