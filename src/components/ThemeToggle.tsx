import { useEffect, useState } from 'react'

function applyTheme(darkMode: boolean) {
  const root = document.documentElement

  if (darkMode) {
    root.classList.add('dark')
    root.style.colorScheme = 'dark'
  } else {
    root.classList.remove('dark')
    root.style.colorScheme = 'light'
  }
}

function getInitialDarkMode() {
  const stored = localStorage.getItem('theme')

  if (stored === 'dark') return true
  if (stored === 'light') return false

  return window.matchMedia('(prefers-color-scheme: dark)').matches
}

function ThemeToggle() {
  const [darkMode, setDarkMode] = useState(getInitialDarkMode)

  useEffect(() => {
    applyTheme(darkMode)
    localStorage.setItem('theme', darkMode ? 'dark' : 'light')
  }, [darkMode])

  useEffect(() => {
    const handleStorageChange = (event: StorageEvent) => {
      if (event.key === 'theme') {
        setDarkMode(event.newValue === 'dark')
      }
    }

    window.addEventListener('storage', handleStorageChange)

    return () => {
      window.removeEventListener('storage', handleStorageChange)
    }
  }, [])

  return (
    <button
      type="button"
      onClick={() => setDarkMode((current) => !current)}
      className="inline-flex h-9 items-center gap-2 rounded-lg border border-slate-200 bg-white px-3 text-sm font-medium text-slate-700 shadow-sm transition hover:bg-slate-100 dark:border-slate-700 dark:bg-slate-900 dark:text-slate-200 dark:hover:bg-slate-800"
      aria-label="Toggle theme"
      title={darkMode ? 'Switch to light mode' : 'Switch to dark mode'}
    >
      <span className="text-base leading-none">
        {darkMode ? '☀' : '☾'}
      </span>
      <span className="hidden sm:inline">
        {darkMode ? 'Light' : 'Dark'}
      </span>
    </button>
  )
}

export default ThemeToggle
