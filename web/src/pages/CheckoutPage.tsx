import { MapPin, Phone, User } from 'lucide-react'
import { useState } from 'react'
import { useNavigate } from 'react-router'
import { toast } from 'sonner'
import { placeOrder, type PaymentMethod } from '../api.ts'
import { useUser } from '../auth.ts'
import { useCart } from '../cart.ts'
import { clearCheckoutKey, getCheckoutKey } from '../checkoutKey.ts'
import Button from '../components/Button.tsx'
import Card from '../components/Card.tsx'
import Field from '../components/Field.tsx'
import TextLink from '../components/TextLink.tsx'
import { showError } from '../errors.ts'
import { formatMoney, onlyDigits } from '../format.ts'
import { useSubmit } from '../useSubmit.ts'

const METHODS: { value: PaymentMethod; label: string; hint: string }[] = [
  { value: 'COD', label: 'Cash on delivery', hint: 'Pay when you get the goods' },
  { value: 'BANK_TRANSFER', label: 'Bank transfer', hint: 'Pay within 15 minutes' },
]

export default function CheckoutPage() {
  const user = useUser()
  const { cart, reload } = useCart()
  const navigate = useNavigate()
  const [name, setName] = useState(user.fullName)
  const [phone, setPhone] = useState('')
  const [address, setAddress] = useState('')
  const [method, setMethod] = useState<PaymentMethod>('COD')

  const { loading, errors, handleSubmit } = useSubmit(async () => {
    // Trying again after a lost answer sends the same key, so there is never a second order.
    const order = await placeOrder(getCheckoutKey(), method, { name, phone, address })
    clearCheckoutKey()
    toast.success(`Order #${order.id} placed`)
    navigate(`/orders/${order.id}`, { replace: true })
    reload().catch(showError)
  })

  if (!cart) return null
  if (cart.items.length === 0 && !loading) {
    return (
      <Card title="Checkout">
        <p>
          Your cart is empty. <TextLink to="/orders">See my orders</TextLink>
        </p>
      </Card>
    )
  }

  return (
    <form className="grid items-start gap-6 lg:grid-cols-[2fr_1fr]" onSubmit={handleSubmit}>
      <Card title="Checkout">
        <div className="mt-8 flex flex-col gap-8">
          <Field
            id="name"
            label="Recipient"
            icon={User}
            autoComplete="name"
            maxLength={100}
            value={name}
            onChange={setName}
            errors={errors['recipient.name']}
          />
          <Field
            id="phone"
            label="Phone"
            icon={Phone}
            inputMode="tel"
            autoComplete="tel-national"
            maxLength={10}
            hint="10 digits, starts with 0"
            value={phone}
            onChange={(value) => setPhone(onlyDigits(value))}
            errors={errors['recipient.phone']}
          />
          <Field
            id="address"
            label="Address"
            icon={MapPin}
            autoComplete="street-address"
            maxLength={300}
            value={address}
            onChange={setAddress}
            errors={errors['recipient.address']}
          />
          <fieldset>
            <legend className="mb-2 font-medium">Payment</legend>
            <div className="grid gap-3 sm:grid-cols-2">
              {METHODS.map((option) => (
                <label
                  key={option.value}
                  className="flex cursor-pointer items-start gap-3 rounded-md border border-slate-300 p-3 has-checked:border-emerald-500 has-checked:bg-emerald-50"
                >
                  <input
                    type="radio"
                    name="method"
                    className="mt-1 accent-emerald-500"
                    checked={method === option.value}
                    onChange={() => setMethod(option.value)}
                  />
                  <span>
                    <span className="block font-medium">{option.label}</span>
                    <span className="text-sm text-slate-500">{option.hint}</span>
                  </span>
                </label>
              ))}
            </div>
          </fieldset>
        </div>
      </Card>
      <Card title="Your order">
        <ul className="mb-4 flex flex-col gap-2 text-sm">
          {cart.items.map((item) => (
            <li key={item.productId} className="flex justify-between gap-4">
              <span>
                {item.quantity} × {item.name}
              </span>
              <span className="whitespace-nowrap">{formatMoney(item.subtotal)}</span>
            </li>
          ))}
        </ul>
        <p className="mb-4 flex justify-between border-t border-slate-200 pt-4 font-semibold">
          <span>Total</span>
          <span className="text-brand">{formatMoney(cart.totalAmount)}</span>
        </p>
        <Button loading={loading} className="w-full">
          Place order
        </Button>
      </Card>
    </form>
  )
}
