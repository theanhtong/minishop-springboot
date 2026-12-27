const STORAGE_KEY = 'checkoutKey'

// All tabs share the key, so ordering the same cart in two tabs creates one order.
export function getCheckoutKey(): string {
  const key = localStorage.getItem(STORAGE_KEY) ?? crypto.randomUUID()
  localStorage.setItem(STORAGE_KEY, key)
  return key
}

// A changed cart is a new order. Without this, an old key could return an old order.
export function clearCheckoutKey() {
  localStorage.removeItem(STORAGE_KEY)
}
