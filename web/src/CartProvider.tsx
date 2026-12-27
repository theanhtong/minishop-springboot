import { useCallback, useEffect, useState, type ReactNode } from 'react'
import { getCart, removeCartItem, setCartItem, type Cart } from './api.ts'
import { useAuth } from './auth.ts'
import { CartContext } from './cart.ts'
import { clearCheckoutKey } from './checkoutKey.ts'
import { showError } from './errors.ts'

const MAX_QUANTITY = 100

export default function CartProvider({ children }: { children: ReactNode }) {
  const { user } = useAuth()
  // Admins have no cart.
  const userId = user?.role === 'CUSTOMER' ? user.id : undefined
  const [cart, setCart] = useState<Cart | null>(null)

  useEffect(() => {
    if (userId === undefined) return
    let ignore = false
    getCart()
      .then((result) => {
        if (!ignore) setCart(result)
      })
      .catch(showError)
    return () => {
      ignore = true
      setCart(null)
    }
  }, [userId])

  const reload = useCallback(async () => setCart(await getCart()), [])

  async function setQuantity(productId: number, quantity: number) {
    clearCheckoutKey()
    setCart(await setCartItem(productId, quantity))
  }

  // The API sets a quantity, so read the cart first. Another tab may have changed it.
  async function add(productId: number, quantity: number) {
    const inCart = (await getCart()).items.find((item) => item.productId === productId)?.quantity ?? 0
    await setQuantity(productId, Math.min(MAX_QUANTITY, inCart + quantity))
  }

  async function remove(productId: number) {
    clearCheckoutKey()
    setCart(await removeCartItem(productId))
  }

  return <CartContext value={{ cart, add, setQuantity, remove, reload }}>{children}</CartContext>
}
