import { Navigate, Outlet, Route, Routes, useLocation } from 'react-router'
import { useAuth } from './auth.ts'
import PublicLayout from './components/PublicLayout.tsx'
import ShopLayout from './components/ShopLayout.tsx'
import AdminEventsPage from './pages/AdminEventsPage.tsx'
import AdminOrdersPage from './pages/AdminOrdersPage.tsx'
import AdminProductsPage from './pages/AdminProductsPage.tsx'
import CartPage from './pages/CartPage.tsx'
import CheckoutPage from './pages/CheckoutPage.tsx'
import LoginPage from './pages/LoginPage.tsx'
import OrderPage from './pages/OrderPage.tsx'
import OrdersPage from './pages/OrdersPage.tsx'
import ProductPage from './pages/ProductPage.tsx'
import ProductsPage from './pages/ProductsPage.tsx'
import RegisterPage from './pages/RegisterPage.tsx'

export default function App() {
  const { user, loading } = useAuth()
  const location = useLocation()
  if (loading) return null

  const isAdmin = user?.role === 'ADMIN'
  // After the login, go back to the page the user wanted.
  const toLogin = <Navigate to="/login" state={{ from: location.pathname }} replace />

  return (
    <Routes>
      <Route element={user ? <Navigate to={location.state?.from ?? '/'} replace /> : <PublicLayout />}>
        <Route path="/login" element={<LoginPage />} />
        <Route path="/register" element={<RegisterPage />} />
      </Route>
      {/* Only decides what to show. The backend checks the role on every request. */}
      <Route element={<ShopLayout />}>
        <Route element={isAdmin ? <Navigate to="/admin/orders" replace /> : <Outlet />}>
          <Route path="/" element={<ProductsPage />} />
          <Route path="/products/:id" element={<ProductPage />} />
          <Route element={user ? <Outlet /> : toLogin}>
            <Route path="/cart" element={<CartPage />} />
            <Route path="/checkout" element={<CheckoutPage />} />
            <Route path="/orders" element={<OrdersPage />} />
            <Route path="/orders/:id" element={<OrderPage />} />
          </Route>
        </Route>
        <Route element={isAdmin ? <Outlet /> : user ? <Navigate to="/" replace /> : toLogin}>
          <Route path="/admin/orders" element={<AdminOrdersPage />} />
          <Route path="/admin/products" element={<AdminProductsPage />} />
          <Route path="/admin/events" element={<AdminEventsPage />} />
        </Route>
      </Route>
      <Route path="*" element={<Navigate to="/" replace />} />
    </Routes>
  )
}
