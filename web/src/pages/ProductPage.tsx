import { useEffect, useState } from 'react'
import { useParams } from 'react-router'
import { getProduct, type Product } from '../api.ts'
import AddToCartButton from '../components/AddToCartButton.tsx'
import ProductIcon from '../components/ProductIcon.tsx'
import QuantityInput from '../components/QuantityInput.tsx'
import StockInfo from '../components/StockInfo.tsx'
import TextLink from '../components/TextLink.tsx'
import { formatMoney } from '../format.ts'

export default function ProductPage() {
  const id = Number(useParams().id)
  const [product, setProduct] = useState<Product | null>(null)
  const [error, setError] = useState<string | null>(null)
  const [quantity, setQuantity] = useState(1)

  useEffect(() => {
    getProduct(id)
      .then(setProduct)
      .catch((reason: Error) => setError(reason.message))
  }, [id])

  if (error) {
    return (
      <p>
        {error}. <TextLink to="/">Back to the products</TextLink>
      </p>
    )
  }
  if (!product) return null

  return (
    <section className="grid gap-8 rounded-xl bg-white p-6 shadow-sm ring-1 ring-slate-200/60 sm:grid-cols-2">
      <div className="flex min-h-56 items-center justify-center rounded-lg bg-emerald-50">
        <ProductIcon name={product.name} size={96} />
      </div>
      <div className="flex flex-col items-start gap-4">
        <h2 className="text-2xl font-semibold">{product.name}</h2>
        <p className="text-3xl font-semibold text-brand">{formatMoney(product.price)}</p>
        <StockInfo product={product} />
        {product.stock > 0 && (
          <QuantityInput
            label="Quantity"
            value={quantity}
            max={Math.min(100, product.stock)}
            onChange={setQuantity}
          />
        )}
        <AddToCartButton product={product} quantity={quantity} />
      </div>
    </section>
  )
}
