import { API_BASE } from '../utils/api'
import { useNavigate, useSearchParams, Link } from 'react-router-dom'
import { useState, useEffect } from 'react'
import Navbar from '../components/Navbar'

function ResetPassword() {
  const navigate = useNavigate()
  const [searchParams] = useSearchParams()

  // Read ?token= from URL and save in tokenRef / state
  const rawToken = searchParams.get('token') || ''
  const [token, setToken] = useState(rawToken)
  const [isTokenMissing, setIsTokenMissing] = useState(!rawToken)

  const [password, setPassword] = useState('')
  const [confirmPassword, setConfirmPassword] = useState('')
  const [error, setError] = useState('')
  const [message, setMessage] = useState('')
  const [submitting, setSubmitting] = useState(false)

  // Remove ?token= from address bar using history.replaceState on initial load
  useEffect(() => {
    if (rawToken) {
      setToken(rawToken)
      window.history.replaceState({}, document.title, window.location.pathname)
    } else if (!token) {
      setIsTokenMissing(true)
    }
  }, [rawToken])

  const handleSubmit = async () => {
    if (!token) {
      setError('This link is invalid or expired')
      return
    }

    if (password.length < 10) {
      setError('Password must be at least 10 characters long.')
      return
    }

    const utf8Length = new TextEncoder().encode(password).length
    if (utf8Length > 72) {
      setError('Password must not exceed 72 bytes.')
      return
    }

    if (password !== confirmPassword) {
      setError('Passwords do not match.')
      return
    }

    try {
      setSubmitting(true)
      setError('')
      setMessage('')

      const response = await fetch(
        `${API_BASE}/api/auth/reset-password`,
        {
          method: 'POST',
          headers: {
            'Content-Type': 'application/json',
          },
          body: JSON.stringify({
            token,
            newPassword: password,
          }),
        }
      )

      if (!response.ok) {
        const data = await response.json().catch(() => ({}))
        throw new Error(data.message || data.error || 'This link is invalid or expired')
      }

      setMessage('Password changed. Redirecting to login...')

      setTimeout(() => {
        navigate('/login')
      }, 1500)
    } catch (submitError) {
      setError('This link is invalid or expired')
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <div className="min-h-screen bg-slate-50 text-slate-900 transition-colors dark:bg-slate-950 dark:text-white">
      <Navbar />

      <div className="px-6 py-16">
        <div className="mx-auto max-w-md">
          <h1 className="text-center text-4xl font-bold">
            Choose a new password
          </h1>

          <p className="mt-3 text-center text-slate-500 dark:text-slate-400">
            Enter your new password below to regain access to your account.
          </p>

          <div className="mt-8 rounded-2xl border border-slate-200 bg-white p-8 shadow-sm dark:border-slate-800 dark:bg-slate-900">
            {isTokenMissing && !token ? (
              <div className="text-center">
                <div className="mx-auto mb-4 flex h-12 w-12 items-center justify-center rounded-full bg-red-100 text-xl text-red-600 dark:bg-red-950/40 dark:text-red-400">
                  ⚠️
                </div>
                <p className="text-base font-semibold text-slate-900 dark:text-white">
                  This link is invalid or expired
                </p>
                <p className="mt-2 text-sm text-slate-500 dark:text-slate-400">
                  Password reset tokens expire after 15 minutes and can only be used once.
                </p>
                <div className="mt-6">
                  <Link
                    to="/forgot-password"
                    className="inline-block rounded-xl bg-slate-900 px-6 py-2.5 text-sm font-semibold text-white hover:bg-slate-800 dark:bg-white dark:text-slate-950 dark:hover:bg-slate-200"
                  >
                    Request new link
                  </Link>
                </div>
              </div>
            ) : (
              <>
                <label className="text-sm text-slate-600 dark:text-slate-300">
                  New password
                </label>

                <input
                  type="password"
                  placeholder="At least 10 characters"
                  value={password}
                  onChange={(e) => setPassword(e.target.value)}
                  className="mt-2 w-full rounded-lg border border-slate-200 bg-slate-50 p-3 text-slate-900 outline-none focus:border-indigo-500 dark:border-slate-700 dark:bg-slate-950 dark:text-white"
                />

                <p className="mt-1 text-xs text-slate-400 dark:text-slate-500">
                  Minimum 10 characters, maximum 72 bytes.
                </p>

                <label className="mt-5 block text-sm text-slate-600 dark:text-slate-300">
                  Confirm password
                </label>

                <input
                  type="password"
                  placeholder="Repeat your new password"
                  value={confirmPassword}
                  onChange={(e) => setConfirmPassword(e.target.value)}
                  onKeyDown={(e) => {
                    if (e.key === 'Enter' && !submitting) handleSubmit()
                  }}
                  className="mt-2 w-full rounded-lg border border-slate-200 bg-slate-50 p-3 text-slate-900 outline-none focus:border-indigo-500 dark:border-slate-700 dark:bg-slate-950 dark:text-white"
                />

                {error && (
                  <div className="mt-4 rounded-xl border border-red-200 bg-red-50 p-3.5 text-sm text-red-600 dark:border-red-900/50 dark:bg-red-950/30 dark:text-red-400">
                    <p className="font-medium">{error}</p>
                    <div className="mt-2">
                      <Link
                        to="/forgot-password"
                        className="text-xs font-semibold underline hover:no-underline"
                      >
                        Request a new reset link →
                      </Link>
                    </div>
                  </div>
                )}

                {message && (
                  <div className="mt-4 rounded-xl border border-emerald-200 bg-emerald-50 p-3.5 text-sm text-emerald-700 dark:border-emerald-900/50 dark:bg-emerald-950/30 dark:text-emerald-300">
                    {message}
                  </div>
                )}

                <button
                  onClick={handleSubmit}
                  disabled={submitting}
                  className="mt-6 w-full rounded-xl bg-slate-900 py-3 font-semibold text-white transition hover:bg-slate-800 disabled:opacity-60 dark:bg-white dark:text-slate-950 dark:hover:bg-slate-200"
                >
                  {submitting ? 'Updating...' : 'Update password'}
                </button>

                <div className="mt-4 flex justify-between text-xs text-slate-500 dark:text-slate-400">
                  <Link
                    to="/forgot-password"
                    className="hover:text-slate-900 hover:underline dark:hover:text-white"
                  >
                    Forgot password?
                  </Link>
                  <Link
                    to="/login"
                    className="hover:text-slate-900 hover:underline dark:hover:text-white"
                  >
                    Back to login
                  </Link>
                </div>
              </>
            )}
          </div>
        </div>
      </div>
    </div>
  )
}

export default ResetPassword
