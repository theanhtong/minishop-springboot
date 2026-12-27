import { createContext, useContext } from 'react'
import type { Cart } from './api.ts'

interface CartState {
  cart: Cart | null
  add: (productId: number, quantity: number) => Promise<void>
  setQuantity: (productId: number, quantity: number) => Promise<void>
  remove: (productId: number) => Promise<void>
  reload: () => Promise<void>
}

export const CartContext = createContext<CartState | null>(null)

export function useCart(): CartState {
  return useContext(CartContext)!
}
