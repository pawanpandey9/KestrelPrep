import { useState, useEffect } from 'react'
import type { ReactNode } from 'react'
import { Link, useLocation, useNavigate } from 'react-router-dom'
import ThemeToggle from './ThemeToggle'
import CandidateSearchBar from './CandidateSearchBar'
import { apiFetch } from '../utils/api'

interface SidebarLayoutProps {
  children: ReactNode
}

function SidebarLayout({ children }: SidebarLayoutProps) {
  const location = useLocation()
  const navigate = useNavigate()
  const [mobileOpen, setMobileOpen] = useState(false)

  const savedUser = localStorage.getItem('user')
  const user = savedUser ? JSON.parse(savedUser) : null
  const token = localStorage.getItem('token') || ''

  const [profileImage, setProfileImage] = useState('')

  // Fetch profile image from backend; runs once per sidebar mount
  useEffect(() => {
    if (!token) return

    let objectUrl = ''

    const fetchImage = async () => {
      try {
        const metaRes = await apiFetch('/api/profile/me')
        if (!metaRes.ok) return
        const meta = await metaRes.json()

        if (meta.profileImageId) {
          const imgRes = await apiFetch('/api/profile/image')
          if (imgRes.ok) {
            const blob = await imgRes.blob()
            objectUrl = URL.createObjectURL(blob)
            setProfileImage(objectUrl)
          }
        }
      } catch {
        // non-critical
      }
    }

    fetchImage()

    return () => {
      if (objectUrl) URL.revokeObjectURL(objectUrl)
    }
  }, [token])

  const handleLogout = () => {
    localStorage.removeItem('token')
    localStorage.removeItem('user')
    navigate('/login')
  }

  const isInterviewActive =
    location.pathname.startsWith('/roles') ||
    location.pathname.startsWith('/setup') ||
    location.pathname.startsWith('/interview')

  const navItems = [
    {
      name: 'Dashboard',
      path: '/dashboard',
      icon: (
        <svg className="h-5 w-5" fill="none" viewBox="0 0 24 24" stroke="currentColor">
          <path strokeLinecap="round" strokeLinejoin="round" strokeWidth={2} d="M4 6a2 2 0 012-2h2a2 2 0 012 2v2a2 2 0 01-2 2H6a2 2 0 01-2-2V6zM14 6a2 2 0 012-2h2a2 2 0 012 2v2a2 2 0 01-2 2h-2a2 2 0 01-2-2V6zM4 16a2 2 0 012-2h2a2 2 0 012 2v2a2 2 0 01-2 2H6a2 2 0 01-2-2v-2zM14 16a2 2 0 012-2h2a2 2 0 012 2v2a2 2 0 01-2 2h-2a2 2 0 01-2-2v-2z" />
        </svg>
      ),
      active: location.pathname === '/dashboard',
    },
    {
      name: 'Interview Practice',
      path: '/roles',
      icon: (
        <svg className="h-5 w-5" fill="none" viewBox="0 0 24 24" stroke="currentColor">
          <path strokeLinecap="round" strokeLinejoin="round" strokeWidth={2} d="M19 11a7 7 0 01-7 7m0 0a7 7 0 01-7-7m7 7v4m0 0H8m4 0h4m-4-8a3 3 0 100-6 3 3 0 000 6z" />
        </svg>
      ),
      active: isInterviewActive,
    },
    {
      name: 'Settings & Profile',
      path: '/profile',
      icon: (
        <svg className="h-5 w-5" fill="none" viewBox="0 0 24 24" stroke="currentColor">
          <path strokeLinecap="round" strokeLinejoin="round" strokeWidth={2} d="M10.325 4.317c.426-1.756 2.924-1.756 3.35 0a1.724 1.724 0 002.573 1.066c1.543-.94 3.31.826 2.37 2.37a1.724 1.724 0 001.065 2.572c1.756.426 1.756 2.924 0 3.35a1.724 1.724 0 00-1.066 2.573c.94 1.543-.826 3.31-2.37 2.37a1.724 1.724 0 00-2.572 1.065c-.426 1.756-2.924 1.756-3.35 0a1.724 1.724 0 00-2.573-1.066c-1.543.94-3.31-.826-2.37-2.37a1.724 1.724 0 00-1.065-2.572c-1.756-.426-1.756-2.924 0-3.35a1.724 1.724 0 001.066-2.573c-.94-1.543.826-3.31 2.37-2.37.996.608 2.296.07 2.572-1.065z" />
          <path strokeLinecap="round" strokeLinejoin="round" strokeWidth={2} d="M15 12a3 3 0 11-6 0 3 3 0 016 0z" />
        </svg>
      ),
      active: location.pathname === '/profile',
    },
  ]

  if (user?.role === 'ADMIN') {
    navItems.push({
      name: 'Question Bank',
      path: '/admin/questions',
      icon: (
        <svg className="h-5 w-5" fill="none" viewBox="0 0 24 24" stroke="currentColor">
          <path strokeLinecap="round" strokeLinejoin="round" strokeWidth={2} d="M12 6.253v13m0-13C10.832 5.477 9.246 5 7.5 5S4.168 5.477 3 6.253v13C4.168 18.477 5.754 18 7.5 18s3.332.477 4.5 1.253m0-13C13.168 5.477 14.754 5 16.5 5c1.747 0 3.332.477 4.5 1.253v13C19.832 18.477 18.247 18 16.5 18c-1.746 0-3.332.477-4.5 1.253" />
        </svg>
      ),
      active: location.pathname === '/admin/questions',
    })
  }

  const sidebarContent = (
    <div className="flex h-full flex-col justify-between p-4">
      <div>
        {/* BRAND */}
        <Link
          to="/dashboard"
          onClick={() => setMobileOpen(false)}
          className="flex items-center gap-3 px-2 py-3"
        >
          <div className="flex h-10 w-10 items-center justify-center rounded-xl bg-indigo-600 text-base font-bold text-white shadow-md shadow-indigo-500/20">
            K
          </div>
          <div>
            <h1 className="text-lg font-bold tracking-tight text-slate-900 dark:text-white">
              Kestrel<span className="text-indigo-600 dark:text-indigo-400">Prep</span>
            </h1>
            <p className="text-[10px] font-semibold uppercase tracking-wider text-slate-400">
              AI Interview Platform
            </p>
          </div>
        </Link>

        {/* NAVIGATION LINKS */}
        <div className="mt-6 space-y-1.5">
          <p className="px-3 text-[11px] font-semibold uppercase tracking-wider text-slate-400">
            Menu
          </p>
          {navItems.map((item) => (
            <Link
              key={item.path}
              to={item.path}
              onClick={() => setMobileOpen(false)}
              className={`flex items-center gap-3 rounded-xl px-3.5 py-2.5 text-sm font-medium transition ${
                item.active
                  ? 'bg-indigo-50 text-indigo-700 shadow-xs dark:bg-indigo-500/10 dark:text-indigo-400'
                  : 'text-slate-600 hover:bg-slate-100 hover:text-slate-950 dark:text-slate-400 dark:hover:bg-slate-800/60 dark:hover:text-white'
              }`}
            >
              <span className={item.active ? 'text-indigo-600 dark:text-indigo-400' : 'text-slate-400'}>
                {item.icon}
              </span>
              <span>{item.name}</span>
            </Link>
          ))}
        </div>
      </div>

      {/* USER & FOOTER */}
      <div className="space-y-3 border-t border-slate-200 pt-4 dark:border-slate-800">
        {/* User Card */}
        <Link
          to="/profile"
          onClick={() => setMobileOpen(false)}
          className="flex items-center gap-3 rounded-xl p-2 transition hover:bg-slate-100 dark:hover:bg-slate-800/60"
        >
          {profileImage ? (
            <img
              src={profileImage}
              alt="Profile"
              className="h-10 w-10 rounded-full border border-slate-200 object-cover dark:border-slate-700"
            />
          ) : (
            <div className="flex h-10 w-10 items-center justify-center rounded-full bg-indigo-50 text-lg text-indigo-600 dark:bg-indigo-500/10 dark:text-indigo-400">
              👤
            </div>
          )}
          <div className="min-w-0 flex-1">
            <p className="truncate text-sm font-semibold text-slate-900 dark:text-white">
              {user?.name || 'User'}
            </p>
            <p className="truncate text-xs text-slate-500 dark:text-slate-400">
              {user?.targetRole || user?.email || 'Student'}
            </p>
          </div>
        </Link>

        {/* Theme Toggle & Sign out */}
        <div className="flex items-center justify-between gap-2 px-1">
          <ThemeToggle />
          <button
            type="button"
            onClick={handleLogout}
            className="flex items-center gap-1.5 rounded-lg border border-slate-200 px-3 py-2 text-xs font-medium text-slate-600 transition hover:bg-red-50 hover:text-red-600 dark:border-slate-700 dark:text-slate-400 dark:hover:bg-red-950/30 dark:hover:text-red-400"
          >
            <span>Sign out</span>
          </button>
        </div>
      </div>
    </div>
  )

  return (
    <div className="min-h-screen bg-slate-50 text-slate-900 transition-colors dark:bg-slate-950 dark:text-white">
      {/* MOBILE TOPBAR */}
      <header className="sticky top-0 z-40 flex h-16 items-center justify-between border-b border-slate-200 bg-white/95 px-4 backdrop-blur-md md:hidden dark:border-slate-800 dark:bg-slate-950/95">
        <Link to="/dashboard" className="flex items-center gap-2">
          <div className="flex h-8 w-8 items-center justify-center rounded-lg bg-indigo-600 text-sm font-bold text-white">
            K
          </div>
          <span className="font-bold text-slate-900 dark:text-white">
            Kestrel<span className="text-indigo-600 dark:text-indigo-400">Prep</span>
          </span>
        </Link>

        <button
          type="button"
          onClick={() => setMobileOpen(!mobileOpen)}
          className="flex h-10 w-10 items-center justify-center rounded-lg border border-slate-200 text-slate-700 dark:border-slate-800 dark:text-slate-300"
          aria-label="Toggle Navigation"
        >
          {mobileOpen ? '✕' : '☰'}
        </button>
      </header>

      {/* MOBILE DRAWER */}
      {mobileOpen && (
        <div className="fixed inset-0 z-50 flex md:hidden">
          <div
            className="fixed inset-0 bg-slate-900/60 backdrop-blur-xs"
            onClick={() => setMobileOpen(false)}
          />
          <div className="relative flex h-full w-72 flex-col overflow-y-auto bg-white shadow-2xl dark:bg-slate-900">
            {sidebarContent}
          </div>
        </div>
      )}

      {/* DESKTOP LAYOUT WITH LEFT SIDEBAR */}
      <div className="flex min-h-screen">
        {/* LEFT SIDEBAR (Sticky on Desktop) */}
        <aside className="sticky top-0 hidden h-screen w-64 shrink-0 border-r border-slate-200 bg-white md:block dark:border-slate-800 dark:bg-slate-900">
          {sidebarContent}
        </aside>

        {/* RIGHT CONTENT AREA */}
        <div className="flex flex-1 flex-col overflow-x-hidden">
          {/* TOP NAVBAR WITH CANDIDATE SEARCH */}
          <header className="sticky top-0 z-30 border-b border-slate-200 bg-white/95 px-4 py-3 backdrop-blur-md md:px-6 dark:border-slate-800 dark:bg-slate-950/95">
            <div className="mx-auto flex max-w-7xl items-center justify-between gap-4">
              <div className="w-full md:max-w-md">
                <CandidateSearchBar />
              </div>

              <div className="hidden items-center gap-3 sm:flex">
                <Link
                  to="/profile"
                  className="text-xs font-medium text-slate-500 transition hover:text-indigo-600 dark:text-slate-400 dark:hover:text-indigo-400"
                >
                  {user?.username ? `@${user.username}` : 'My Profile'}
                </Link>
              </div>
            </div>
          </header>

          <div className="flex-1">
            {children}
          </div>
        </div>
      </div>
    </div>
  )
}

export default SidebarLayout
