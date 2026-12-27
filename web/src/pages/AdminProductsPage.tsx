import { Banknote, Boxes, Pencil, Plus, Tag } from 'lucide-react'
import { useEffect, useState } from 'react'
import { toast } from 'sonner'
import { adjustStock, createProduct, getProducts, updateProduct, type Page, type Product } from '../api.ts'
import Button from '../components/Button.tsx'
import Card from '../components/Card.tsx'
import Field from '../components/Field.tsx'
import Modal from '../components/Modal.tsx'
import Pager from '../components/Pager.tsx'
import ProductIcon from '../components/ProductIcon.tsx'
import Table from '../components/Table.tsx'
import { showError } from '../errors.ts'
import { formatMoney, onlyDigits } from '../format.ts'
import { useSubmit } from '../useSubmit.ts'

export default function AdminProductsPage() {
  const [products, setProducts] = useState<Page<Product> | null>(null)
  const [page, setPage] = useState(0)
  const [version, setVersion] = useState(0)
  // null: no popup
  const [editing, setEditing] = useState<Product | 'new' | null>(null)

  useEffect(() => {
    let ignore = false
    getProducts(page, 10)
      .then((result) => {
        if (!ignore) setProducts(result)
      })
      .catch(showError)
    return () => {
      ignore = true
    }
  }, [page, version])

  function finish() {
    setEditing(null)
    setVersion((value) => value + 1)
  }

  const newButton = (
    <Button onClick={() => setEditing('new')}>
      <Plus size={16} aria-hidden /> New product
    </Button>
  )

  return (
    <Card title="Products" action={newButton}>
      <Table
        head={
          <>
            <th>Product</th>
            <th className="text-right">Price</th>
            <th className="text-right">Stock</th>
            <th className="text-right">Sold</th>
            <th aria-label="Edit" />
          </>
        }
      >
        {products?.items.map((product) => (
          <tr key={product.id}>
            <td className="min-w-48">
              <span className="flex items-center gap-3 font-medium">
                <ProductIcon name={product.name} size={24} /> {product.name}
              </span>
            </td>
            <td className="text-right whitespace-nowrap">{formatMoney(product.price)}</td>
            <td className={`text-right ${product.stock === 0 ? 'font-medium text-red-600' : ''}`}>{product.stock}</td>
            <td className="text-right">{product.soldCount}</td>
            <td className="text-right">
              <Button variant="secondary" aria-label={`Edit ${product.name}`} onClick={() => setEditing(product)}>
                <Pencil size={16} aria-hidden /> Edit
              </Button>
            </td>
          </tr>
        ))}
      </Table>
      {products && <Pager page={page} totalPages={products.totalPages} onChange={setPage} />}
      {editing === 'new' && (
        <Modal title="New product" onClose={() => setEditing(null)}>
          <ProductForm
            submitLabel="Create"
            onSubmit={async (name, price) => {
              await createProduct(name, price)
              toast.success('Product created', { description: 'It has no stock yet.' })
              setPage(0)
              finish()
            }}
          />
        </Modal>
      )}
      {editing && editing !== 'new' && (
        <Modal title="Edit product" onClose={() => setEditing(null)}>
          <ProductForm
            product={editing}
            submitLabel="Save"
            onSubmit={async (name, price) => {
              await updateProduct(editing.id, name, price)
              toast.success('Product saved')
              finish()
            }}
          />
          <h3 className="mt-6 mb-4 border-t border-slate-200 pt-4 font-medium">Stock: {editing.stock}</h3>
          <StockForm product={editing} onDone={finish} />
        </Modal>
      )}
    </Card>
  )
}

interface ProductFormProps {
  product?: Product
  submitLabel: string
  onSubmit: (name: string, price: number) => Promise<void>
}

function ProductForm({ product, submitLabel, onSubmit }: ProductFormProps) {
  const [name, setName] = useState(product?.name ?? '')
  const [price, setPrice] = useState(product ? String(product.price) : '')

  const { loading, errors, handleSubmit } = useSubmit(() => onSubmit(name, Number(price)))

  return (
    <form className="flex flex-col items-start gap-8 *:w-full" onSubmit={handleSubmit}>
      <Field
        id="name"
        label="Name"
        icon={Tag}
        maxLength={200}
        value={name}
        onChange={setName}
        errors={errors.name}
      />
      <Field
        id="price"
        label="Price"
        icon={Banknote}
        inputMode="numeric"
        maxLength={10}
        hint={price ? formatMoney(Number(price)) : undefined}
        value={price}
        onChange={(value) => setPrice(onlyDigits(value))}
        errors={errors.price}
      />
      <Button loading={loading}>{submitLabel}</Button>
    </form>
  )
}

function StockForm({ product, onDone }: { product: Product; onDone: () => void }) {
  const [removing, setRemoving] = useState(false)
  const [quantity, setQuantity] = useState('')
  const change = removing ? -Number(quantity) : Number(quantity)

  const { loading, errors, handleSubmit } = useSubmit(async () => {
    const { stock } = await adjustStock(product.id, change)
    toast.success(`${product.name} now has ${stock} in stock`)
    onDone()
  })

  return (
    <form className="flex flex-col items-start gap-8 *:w-full" onSubmit={handleSubmit}>
      <div className="flex gap-6">
        {[false, true].map((value) => (
          <label key={String(value)} className="flex cursor-pointer items-center gap-2">
            <input
              type="radio"
              name="direction"
              className="accent-emerald-600"
              checked={removing === value}
              onChange={() => setRemoving(value)}
            />
            {value ? 'Remove' : 'Add'}
          </label>
        ))}
      </div>
      <Field
        id="stock"
        label="Quantity"
        icon={Boxes}
        inputMode="numeric"
        maxLength={7}
        hint={quantity && product.stock + change >= 0 ? `New stock: ${product.stock + change}` : undefined}
        value={quantity}
        onChange={(value) => setQuantity(onlyDigits(value))}
        errors={errors.quantity}
      />
      <Button loading={loading} variant="secondary">
        {removing ? 'Remove stock' : 'Add stock'}
      </Button>
    </form>
  )
}
