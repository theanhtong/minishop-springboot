import {
  Activity,
  ClipboardList,
  LayoutGrid,
  LogIn,
  LogOut,
  Package,
  ShoppingCart,
  Store,
  type LucideIcon,
} from 'lucide-react'
import { Link, NavLink, Outlet, useNavigate } from 'react-router'
import { toast } from 'sonner'
import { logout } from '../api.ts'
import { useAuth } from '../auth.ts'
import { useCart } from '../cart.ts'
import { showError } from '../errors.ts'

const LINK = 'flex items-center gap-2 rounded-md px-3 py-1.5 hover:bg-emerald-50'

export default function ShopLayout() {
  const { user, setUser } = useAuth()
  const { cart } = useCart()
  const navigate = useNavigate()
  const cartCount = cart?.items.reduce((sum, item) => sum + item.quantity, 0) ?? 0

  async function handleLogout() {
    // Leave the page first, or the next user would land on it after the login.
    navigate('/')
    try {
      await logout()
      setUser(null)
      toast.success(`Goodbye, ${user!.fullName}!`, { description: 'You have successfully logged out.' })
    } catch (error) {
      showError(error)
    }
  }

  const isAdmin = user?.role === 'ADMIN'
  let links: { to: string; label: string; icon: LucideIcon }[] = [{ to: '/', label: 'Products', icon: LayoutGrid }]
  if (isAdmin) {
    links = [
      { to: '/admin/orders', label: 'Orders', icon: ClipboardList },
      { to: '/admin/products', label: 'Products', icon: Package },
      { to: '/admin/events', label: 'Events', icon: Activity },
    ]
  } else if (user) {
    links.push(
      { to: '/orders', label: 'My orders', icon: ClipboardList },
      { to: '/cart', label: cartCount > 0 ? `Cart (${cartCount})` : 'Cart', icon: ShoppingCart },
    )
  }
  const linkClass = ({ isActive }: { isActive: boolean }) =>
    `${LINK} ${isActive ? 'font-medium text-emerald-600' : ''}`

  return (
    <div className={`mx-auto p-4 sm:p-8 ${isAdmin ? 'max-w-7xl' : 'max-w-5xl'}`}>
      <header className="mb-8 flex flex-wrap items-center justify-between gap-x-6 gap-y-3">
        <h1 className="text-2xl font-medium text-brand">
          <Link to="/" className="flex items-center gap-2">
            <Store size={26} aria-hidden /> Mini Shop
            {isAdmin && <span className="rounded-full bg-emerald-100 px-2.5 py-0.5 text-sm text-emerald-800">Admin</span>}
          </Link>
        </h1>
        <nav className="flex flex-wrap items-center gap-1">
          {links.map(({ to, label, icon: Icon }) => (
            <NavLink key={to} to={to} end={to === '/'} className={linkClass}>
              <Icon size={16} aria-hidden /> {label}
            </NavLink>
          ))}
          {user ? (
            <button onClick={handleLogout} className={`${LINK} cursor-pointer`}>
              <LogOut size={16} aria-hidden /> Logout
            </button>
          ) : (
            <NavLink to="/login" className={linkClass}>
              <LogIn size={16} aria-hidden /> Login
            </NavLink>
          )}
        </nav>
      </header>
      <main className="flex flex-col gap-6">
        <Outlet />
      </main>
    </div>
  )
}
