import { IdCard, Lock, Mail } from 'lucide-react'
import { useState } from 'react'
import { useLocation } from 'react-router'
import { toast } from 'sonner'
import { login, register } from '../api.ts'
import { useAuth } from '../auth.ts'
import Button from '../components/Button.tsx'
import Field from '../components/Field.tsx'
import TextLink from '../components/TextLink.tsx'
import { useSubmit } from '../useSubmit.ts'

export default function RegisterPage() {
  const { setUser } = useAuth()
  const { state } = useLocation()
  const [fullName, setFullName] = useState('')
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')

  const { loading, errors, handleSubmit } = useSubmit(async () => {
    await register({ email, password, fullName })
    const user = await login(email, password)
    setUser(user)
    toast.success(`Welcome, ${user.fullName}!`, { description: 'Your account is ready.' })
  })

  return (
    <form className="flex flex-col gap-8" onSubmit={handleSubmit}>
      <Field
        id="fullName"
        label="Full name"
        icon={IdCard}
        autoComplete="name"
        value={fullName}
        onChange={setFullName}
        errors={errors.fullName}
      />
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
        autoComplete="new-password"
        hint="At least 8 characters"
        value={password}
        onChange={setPassword}
        errors={errors.password}
      />
      <Button loading={loading}>Create account</Button>
      <p className="text-center text-sm">
        <TextLink to="/login" state={state}>
          I already have an account
        </TextLink>
      </p>
    </form>
  )
}
