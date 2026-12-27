import { ShoppingCart } from 'lucide-react'
import { useLocation, useNavigate } from 'react-router'
import { toast } from 'sonner'
import type { Product } from '../api.ts'
import { useAuth } from '../auth.ts'
import { useCart } from '../cart.ts'
import ActionButton from './ActionButton.tsx'

export default function AddToCartButton({ product, quantity = 1 }: { product: Product; quantity?: number }) {
  const { user } = useAuth()
  const { add } = useCart()
  const navigate = useNavigate()
  const location = useLocation()

  async function handleAdd() {
    if (!user) {
      navigate('/login', { state: { from: location.pathname } })
      return
    }
    await add(product.id, quantity)
    toast.success('Added to your cart', { description: product.name, id: 'cart' })
  }

  return (
    <ActionButton
      onAction={handleAdd}
      disabled={product.stock === 0}
      aria-label={product.stock === 0 ? `${product.name} is sold out` : `Add ${product.name} to cart`}
    >
      <ShoppingCart size={16} aria-hidden /> {product.stock === 0 ? 'Sold out' : 'Add to cart'}
    </ActionButton>
  )
}
