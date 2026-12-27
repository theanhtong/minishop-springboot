import { Trash2 } from 'lucide-react'
import { useEffect, useState } from 'react'
import { Link, useNavigate } from 'react-router'
import { useCart } from '../cart.ts'
import Button from '../components/Button.tsx'
import Card from '../components/Card.tsx'
import ProductIcon from '../components/ProductIcon.tsx'
import QuantityInput from '../components/QuantityInput.tsx'
import TextLink from '../components/TextLink.tsx'
import { showError } from '../errors.ts'
import { formatMoney } from '../format.ts'

export default function CartPage() {
  const { cart, setQuantity, remove, reload } = useCart()
  const navigate = useNavigate()
  const [saving, setSaving] = useState(false)

  // Prices and stock may have changed since the last visit.
  useEffect(() => {
    reload().catch(showError)
  }, [reload])

  async function save(action: () => Promise<void>) {
    setSaving(true)
    try {
      await action()
    } catch (error) {
      showError(error)
    } finally {
      setSaving(false)
    }
  }

  if (!cart) return null
  if (cart.items.length === 0) {
    return (
      <Card title="Your cart">
        <p>
          Your cart is empty. <TextLink to="/">See the products</TextLink>
        </p>
      </Card>
    )
  }

  const notEnough = cart.items.some((item) => item.quantity > item.stock)

  return (
    <Card title="Your cart">
      <ul className="divide-y divide-slate-200">
        {cart.items.map((item) => (
          <li key={item.productId} className="flex flex-wrap items-center gap-x-4 gap-y-2 py-4">
            <ProductIcon name={item.name} size={32} />
            <div className="min-w-40 flex-1">
              <Link to={`/products/${item.productId}`} className="font-medium hover:text-emerald-600">
                {item.name}
              </Link>
              <p className="text-sm text-slate-500">{formatMoney(item.price)}</p>
              {item.quantity > item.stock && (
                <p className="text-sm text-red-600">
                  {item.stock === 0 ? 'Sold out' : `Only ${item.stock} left`}
                </p>
              )}
            </div>
            <QuantityInput
              label={`Quantity of ${item.name}`}
              value={item.quantity}
              max={Math.min(100, item.stock)}
              disabled={saving}
              onChange={(quantity) => save(() => setQuantity(item.productId, quantity))}
            />
            <span className="w-28 text-right font-medium">{formatMoney(item.subtotal)}</span>
            <button
              aria-label={`Remove ${item.name}`}
              disabled={saving}
              onClick={() => save(() => remove(item.productId))}
              className="cursor-pointer rounded-md p-2 text-slate-500 hover:bg-red-50 hover:text-red-600"
            >
              <Trash2 size={18} />
            </button>
          </li>
        ))}
      </ul>
      <div className="mt-4 flex flex-wrap items-center justify-between gap-4 border-t border-slate-200 pt-4">
        <p>
          Total: <strong className="text-xl text-brand">{formatMoney(cart.totalAmount)}</strong>
        </p>
        <Button disabled={notEnough || saving} onClick={() => navigate('/checkout')}>
          Checkout
        </Button>
      </div>
    </Card>
  )
}
