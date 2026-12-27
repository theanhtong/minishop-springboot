import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import { BrowserRouter } from 'react-router'
import { Toaster } from 'sonner'
import App from './App.tsx'
import AuthProvider from './AuthProvider.tsx'
import CartProvider from './CartProvider.tsx'
import './main.css'

createRoot(document.getElementById('root')!).render(
  <StrictMode>
    <BrowserRouter>
      <AuthProvider>
        <CartProvider>
          <App />
        </CartProvider>
      </AuthProvider>
    </BrowserRouter>
    <Toaster position="bottom-right" richColors closeButton style={{ fontFamily: 'inherit' }} />
  </StrictMode>,
)
