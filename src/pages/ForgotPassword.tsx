import { API_BASE } from '../utils/api'
import { useNavigate } from 'react-router-dom'
import { useState, useEffect } from 'react'
import Navbar from '../components/Navbar'

function ForgotPassword() {
  const navigate = useNavigate()

  const [email, setEmail] = useState('')
  const [error, setError] = useState('')
  const [message, setMessage] = useState('')
  const [submitting, setSubmitting] = useState(false)
  const [countdown, setCountdown] = useState(0)

  useEffect(() => {
    if (countdown <= 0) return
    const timer = setInterval(() => {
      setCountdown((prev) => (prev > 1 ? prev - 1 : 0))
    }, 1000)
    return () => clearInterval(timer)
  }, [countdown])

  const handleSubmit = async () => {
    const trimmedEmail = email.trim().toLowerCase()
    if (!trimmedEmail) {
      setError('Please enter your email address.')
      return
    }

    if (!trimmedEmail.includes('@') || !trimmedEmail.includes('.')) {
      setError('Please enter a valid email address.')
      return
    }

    try {
      setSubmitting(true)
      setError('')
      setMessage('')

      const response = await fetch(
        `${API_BASE}/api/auth/forgot-password`,
        {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ email: trimmedEmail }),
        }
      )

      if (response.status === 429) {
        const retryHeader = response.headers.get('Retry-After')
        const data = await response.json().catch(() => ({}))
        let seconds = retryHeader ? parseInt(retryHeader, 10) : 0
        if (!seconds || isNaN(seconds)) {
          const match = String(data.message || '').match(/(\d+)\s*second/)
          seconds = match ? parseInt(match[1], 10) : 60
        }
        setCountdown(seconds)
        setError(`Too many requests. Please wait ${seconds}s before trying again.`)
        return
      }

      if (response.status === 503) {
        setError('The service is temporarily unavailable. Please try again shortly.')
        return
      }

      const data = await response.json().catch(() => ({}))

      if (!response.ok) {
        setError(data.message || data.error || 'The service is temporarily unavailable. Please try again shortly.')
        return
      }

      setMessage(
        data.message || 'If an account exists, a reset link has been sent.'
      )
    } catch (submitError) {
      setError('The service is temporarily unavailable. Please try again shortly.')
    } finally {
      setSubmitting(false)
    }
  }

  const isButtonDisabled = submitting || countdown > 0

  return (
    <div className="min-h-screen bg-slate-50 text-slate-900 transition-colors dark:bg-slate-950 dark:text-white">
      <Navbar />

      <div className="px-6 py-16">
        <div className="mx-auto max-w-md">
          <h1 className="text-center text-4xl font-bold">Reset your password</h1>

          <p className="mt-3 text-center text-slate-500 dark:text-slate-400">
            Enter the email address associated with your account. If it exists, we will email you a secure reset link.
          </p>

          <div className="mt-8 rounded-2xl border border-slate-200 bg-white p-8 shadow-sm dark:border-slate-800 dark:bg-slate-900">
            {/* Icon */}
            <div className="mx-auto mb-6 flex h-14 w-14 items-center justify-center rounded-full bg-amber-100 text-2xl dark:bg-amber-950/40">
              🔑
            </div>

            <label className="block text-sm text-slate-600 dark:text-slate-300">
              Email address
            </label>

            <input
              type="email"
              placeholder="you@example.com"
              value={email}
              onChange={(e) => setEmail(e.target.value)}
              onKeyDown={(e) => {
                if (e.key === 'Enter' && !isButtonDisabled) handleSubmit()
              }}
              className="mt-2 w-full rounded-lg border border-slate-200 bg-slate-50 p-3 text-slate-900 outline-none focus:border-indigo-500 dark:border-slate-700 dark:bg-slate-950 dark:text-white"
            />

            {error && (
              <div className="mt-4 rounded-xl border border-red-200 bg-red-50 p-3 text-sm text-red-600 dark:border-red-900/50 dark:bg-red-950/30 dark:text-red-400">
                {error}
              </div>
            )}

            {message && (
              <div className="mt-4 rounded-xl border border-emerald-200 bg-emerald-50 p-3.5 text-sm text-emerald-700 dark:border-emerald-900/50 dark:bg-emerald-950/30 dark:text-emerald-300">
                <p>{message}</p>
                <p className="mt-2 text-xs text-emerald-600 dark:text-emerald-400">
                  Click the link in the email to choose a new password. The link expires in 15 minutes.
                </p>
              </div>
            )}

            <button
              onClick={handleSubmit}
              disabled={isButtonDisabled}
              className="mt-6 w-full rounded-xl bg-slate-900 py-3 font-semibold text-white hover:bg-slate-800 disabled:opacity-60 dark:bg-white dark:text-slate-950 dark:hover:bg-slate-200"
            >
              {submitting
                ? 'Sending…'
                : countdown > 0
                ? `Wait ${countdown}s`
                : 'Send reset link'}
            </button>

            <button
              type="button"
              onClick={() => navigate('/login')}
              className="mt-4 w-full text-sm text-slate-500 hover:text-slate-900 dark:text-slate-400 dark:hover:text-white"
            >
              ← Back to login
            </button>
          </div>
        </div>
      </div>
    </div>
  )
}

export default ForgotPassword
