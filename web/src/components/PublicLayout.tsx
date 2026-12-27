import { Link, Outlet } from 'react-router'

export default function PublicLayout() {
  return (
    <main className="mx-auto max-w-xl p-8">
      <h1 className="mb-10 text-center text-4xl font-medium text-brand sm:text-[2.6rem]">
        <Link to="/">Welcome to Mini Shop!</Link>
      </h1>
      <Outlet />
    </main>
  )
}
