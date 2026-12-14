import { Link, useNavigate } from 'react-router-dom'
import { useState } from 'react'
import ThemeToggle from './ThemeToggle'
import CandidateSearchBar from './CandidateSearchBar'

function Navbar() {
  const navigate = useNavigate()

  const [user, setUser] = useState(() => {
    const savedUser = localStorage.getItem('user')

    return savedUser ? JSON.parse(savedUser) : null
  })

  const userKey = user?.id || user?.email || 'guest'

  const profileImage =
    localStorage.getItem(`profileImage_${userKey}`) || ''

  const handleLogout = () => {
    localStorage.removeItem('token')
    localStorage.removeItem('user')

    setUser(null)

    navigate('/login')
  }

  return (
    <nav className="sticky top-0 z-50 border-b border-slate-200 bg-white/95 backdrop-blur-xl dark:border-slate-800 dark:bg-slate-950/95">

      <div className="mx-auto flex h-16 max-w-7xl items-center justify-between px-6">

        {/* LOGO */}

        <Link
          to={user ? '/dashboard' : '/'}
          className="flex items-center gap-3"
        >

          <div className="flex h-9 w-9 items-center justify-center rounded-lg bg-slate-900 text-sm font-bold text-white dark:bg-white dark:text-slate-900">
            K
          </div>

          <div>
            <h1 className="text-lg font-bold tracking-tight text-slate-900 dark:text-white">
              Kestrel<span className="text-indigo-600 dark:text-indigo-400">Prep</span>
            </h1>

            <p className="hidden text-[9px] font-medium uppercase tracking-[0.18em] text-slate-400 sm:block">
              AI Interview Platform
            </p>
          </div>

        </Link>


        {/* NAVIGATION */}

        <div className="hidden items-center gap-8 md:flex">

          {!user ? (
            <>
              <a
                href="#features"
                className="text-sm font-medium text-slate-600 transition hover:text-slate-950 dark:text-slate-400 dark:hover:text-white"
              >
                Features
              </a>

              <a
                href="#how-it-works"
                className="text-sm font-medium text-slate-600 transition hover:text-slate-950 dark:text-slate-400 dark:hover:text-white"
              >
                How it works
              </a>

              <a
                href="#roles"
                className="text-sm font-medium text-slate-600 transition hover:text-slate-950 dark:text-slate-400 dark:hover:text-white"
              >
                Roles
              </a>
            </>
          ) : (
            <>
              <Link
                to="/dashboard"
                className="text-sm font-medium text-slate-600 transition hover:text-slate-950 dark:text-slate-400 dark:hover:text-white"
              >
                Dashboard
              </Link>

              <Link
                to="/roles"
                className="text-sm font-medium text-slate-600 transition hover:text-slate-950 dark:text-slate-400 dark:hover:text-white"
              >
                Interviews
              </Link>

              <Link
                to="/profile"
                className="text-sm font-medium text-slate-600 transition hover:text-slate-950 dark:text-slate-400 dark:hover:text-white"
              >
                Profile
              </Link>
            </>
          )}

        </div>
        {user?.role === 'ADMIN' && (
  <Link
    to="/admin/questions"
    className="text-sm font-medium text-indigo-600 transition hover:text-indigo-800"
  >
    Question Bank
  </Link>
)}


        {/* CANDIDATE SEARCH */}

        <div className="mx-4 hidden w-64 lg:block xl:w-72">
          <CandidateSearchBar />
        </div>


        {/* RIGHT SIDE */}

        <div className="flex items-center gap-3">

          {/* THEME TOGGLE */}

          <ThemeToggle />


          {/* LOGGED OUT */}

          {!user ? (
            <>
              <Link
                to="/login"
                className="hidden rounded-lg px-4 py-2 text-sm font-medium text-slate-600 transition hover:bg-slate-100 hover:text-slate-950 sm:block dark:text-slate-300 dark:hover:bg-slate-900 dark:hover:text-white"
              >
                Login
              </Link>

              <Link
                to="/signup"
                className="rounded-lg bg-slate-900 px-4 py-2 text-sm font-semibold text-white transition hover:bg-slate-800 dark:bg-white dark:text-slate-900 dark:hover:bg-slate-200"
              >
                Get Started
              </Link>
            </>
          ) : (

            /* LOGGED IN */

            <>
              <Link
                to="/profile"
                className="flex items-center gap-3 rounded-lg px-2 py-1.5 transition hover:bg-slate-100 dark:hover:bg-slate-900"
              >

                {profileImage ? (
                  <img
                    src={profileImage}
                    alt="Profile"
                    className="h-8 w-8 rounded-full border border-slate-200 object-cover dark:border-slate-700"
                  />
                ) : (
                  <div className="flex h-8 w-8 items-center justify-center rounded-full bg-slate-100 text-sm dark:bg-slate-800">
                    👤
                  </div>
                )}

                <div className="hidden text-left sm:block">
                  <p className="text-sm font-semibold text-slate-900 dark:text-white">
                    {user?.name || 'User'}
                  </p>

                  <p className="text-xs text-slate-500">
                    Profile
                  </p>
                </div>

              </Link>

              <button
                onClick={handleLogout}
                className="hidden rounded-lg border border-slate-200 px-3 py-2 text-sm font-medium text-slate-600 transition hover:bg-slate-100 hover:text-slate-900 sm:block dark:border-slate-700 dark:text-slate-300 dark:hover:bg-slate-800 dark:hover:text-white"
              >
                Sign Out
              </button>
            </>
          )}

        </div>

      </div>

      {/* MOBILE CANDIDATE SEARCH */}
      <div className="border-t border-slate-100 px-6 py-2.5 lg:hidden dark:border-slate-800/80">
        <CandidateSearchBar />
      </div>

    </nav>
  )
}

export default Navbar