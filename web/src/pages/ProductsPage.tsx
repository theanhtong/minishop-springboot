import { useEffect, useState } from 'react'
import { Link } from 'react-router'
import { getProducts, type Page, type Product } from '../api.ts'
import AddToCartButton from '../components/AddToCartButton.tsx'
import Pager from '../components/Pager.tsx'
import ProductIcon from '../components/ProductIcon.tsx'
import StockInfo from '../components/StockInfo.tsx'
import { showError } from '../errors.ts'
import { formatMoney } from '../format.ts'

const PAGE_SIZE = 12

export default function ProductsPage() {
  const [products, setProducts] = useState<Page<Product> | null>(null)
  const [page, setPage] = useState(0)

  useEffect(() => {
    // Ignore a slow answer for a page the user already left.
    let ignore = false
    getProducts(page, PAGE_SIZE)
      .then((result) => {
        if (!ignore) setProducts(result)
      })
      .catch(showError)
    return () => {
      ignore = true
    }
  }, [page])

  return (
    <section>
      <h2 className="mb-4 text-xl font-semibold">Products</h2>
      {products?.items.length === 0 && <p className="text-slate-500">No products yet.</p>}
      <ul className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
        {products?.items.map((product) => (
          <li key={product.id} className="flex flex-col rounded-xl bg-white p-4 shadow-sm ring-1 ring-slate-200/60">
            <Link to={`/products/${product.id}`} className="group mb-4 flex-1">
              <span className="mb-3 flex h-28 items-center justify-center rounded-lg bg-emerald-50">
                <ProductIcon name={product.name} size={48} />
              </span>
              <span className="font-medium group-hover:text-emerald-600">{product.name}</span>
              <span className="block mb-2 text-lg font-semibold text-brand">{formatMoney(product.price)}</span>
              <StockInfo product={product} />
            </Link>
            <AddToCartButton product={product} />
          </li>
        ))}
      </ul>
      {products && <Pager page={page} totalPages={products.totalPages} onChange={setPage} />}
    </section>
  )
}
