import { Lock, Mail } from 'lucide-react'
import { useState } from 'react'
import { useLocation } from 'react-router'
import { toast } from 'sonner'
import { login } from '../api.ts'
import { useAuth } from '../auth.ts'
import Button from '../components/Button.tsx'
import Field from '../components/Field.tsx'
import TextLink from '../components/TextLink.tsx'
import { useSubmit } from '../useSubmit.ts'

export default function LoginPage() {
  const { setUser } = useAuth()
  const { state } = useLocation()
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')

  const { loading, errors, handleSubmit } = useSubmit(async () => {
    const user = await login(email, password)
    setUser(user)
    toast.success(`Hello, ${user.fullName}!`, { description: 'You have successfully logged in.' })
  })

  return (
    <form className="flex flex-col gap-8" onSubmit={handleSubmit}>
      <Field
        id="email"
        label="Email"
        icon={Mail}
        type="email"
        autoComplete="username"
        value={email}
        onChange={setEmail}
        errors={errors.email}
      />
      <Field
        id="password"
        label="Password"
        icon={Lock}
        type="password"
        autoComplete="current-password"
        value={password}
        onChange={setPassword}
        errors={errors.password}
      />
      <Button loading={loading}>Login</Button>
      <p className="flex flex-wrap justify-center gap-x-4 gap-y-2 text-sm">
        <TextLink to="/register" state={state}>
          Create an account
        </TextLink>
        <TextLink to="/">Back to the products</TextLink>
      </p>
    </form>
  )
}
