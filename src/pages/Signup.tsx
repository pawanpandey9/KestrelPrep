import { API_BASE } from '../utils/api'
import { Link, useNavigate } from 'react-router-dom'
import { useState } from 'react'
import Navbar from '../components/Navbar'

function Signup() {
  const navigate = useNavigate()

  const [name, setName] = useState('')
  const [username, setUsername] = useState('')
  const [email, setEmail] = useState('')
  const [targetRole, setTargetRole] = useState('')
  const [password, setPassword] = useState('')
  const [confirmPassword, setConfirmPassword] = useState('')

  const [showPassword, setShowPassword] = useState(false)
  const [showConfirmPassword, setShowConfirmPassword] = useState(false)

  const [error, setError] = useState('')
  const [success, setSuccess] = useState('')
  const [loading, setLoading] = useState(false)

  const hasSpecial = /[!@#$%^&*()_+\-=[\]{};':"\\|,.<>/?~`]/.test(password)
  const hasMinLength = password.length >= 8

  const getPasswordStrength = () => {
    if (password.length === 0) return ''
    if (!hasMinLength) return 'Weak (too short)'
    if (!hasSpecial) return 'Weak (missing symbol like *@)'
    const hasNumber = /\d/.test(password)
    const hasUppercase = /[A-Z]/.test(password)
    if (hasNumber && hasSpecial && hasUppercase) return 'Strong'
    return 'Medium'
  }

  const passwordStrength = getPasswordStrength()
  let strengthClass = 'text-red-500'
  if (passwordStrength === 'Medium') strengthClass = 'text-yellow-500'
  if (passwordStrength === 'Strong') strengthClass = 'text-emerald-500'

  const handleSignup = async () => {
    setError('')
    setSuccess('')

    if (!name.trim() || !email.trim() || !targetRole || !password || !confirmPassword) {
      setError('Please fill in all fields.')
      return
    }

    if (!email.trim().includes('@') || !email.trim().includes('.')) {
      setError('Please enter a valid email address.')
      return
    }

    if (!hasMinLength) {
      setError('Password must be at least 8 characters long.')
      return
    }

    if (!hasSpecial) {
      setError('Password must contain at least one special symbol (e.g., *, @, #, $, !).')
      return
    }

    if (password !== confirmPassword) {
      setError('Passwords do not match.')
      return
    }

    try {
      setLoading(true)
      const response = await fetch(`${API_BASE}/api/auth/signup`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          name: name.trim(),
          username: username.trim() ? username.trim().replace(/^@/, '').toLowerCase() : undefined,
          email: email.trim().toLowerCase(),
          password: password,
          targetRole: targetRole,
        }),
      })

      const data = await response.json().catch(() => ({}))

      if (!response.ok) {
        throw new Error(data.message || data.error || 'Signup failed. Please check your details.')
      }

      setSuccess('Account created successfully! Redirecting to login...')
      setTimeout(() => {
        navigate('/login')
      }, 1500)
    } catch (err) {
      if (err instanceof TypeError && err.message.includes('fetch')) {
        setError('Cannot connect to backend server. Please make sure the backend is running.')
      } else if (err instanceof Error) {
        setError(err.message)
      } else {
        setError('Could not create account. Please try again.')
      }
    } finally {
      setLoading(false)
    }
  }

  return (
    <div className="min-h-screen bg-slate-50 text-slate-900 transition-colors dark:bg-slate-950 dark:text-white">
      <Navbar />

      <div className="px-6 py-16">
        <div className="mx-auto max-w-md">
          <h1 className="text-center text-4xl font-bold">Create your account</h1>

          <p className="mt-3 text-center text-slate-500 dark:text-slate-400">
            Start preparing for your next interview.
          </p>

          <div className="mt-8 rounded-2xl border border-slate-200 bg-white p-8 shadow-sm dark:border-slate-800 dark:bg-slate-900">
            {/* Name */}
            <label className="text-sm text-slate-600 dark:text-slate-300">Name</label>
            <input
              type="text"
              placeholder="Your name"
              value={name}
              onChange={(e) => setName(e.target.value)}
              className="mt-2 w-full rounded-lg border border-slate-200 bg-slate-50 p-3 text-slate-900 outline-none focus:border-indigo-500 dark:border-slate-700 dark:bg-slate-950 dark:text-white"
            />

            {/* Username (Optional) */}
            <label className="mt-5 block text-sm text-slate-600 dark:text-slate-300">
              Username <span className="text-xs text-slate-400">(optional, for public profile search)</span>
            </label>
            <div className="mt-2 flex items-center rounded-lg border border-slate-200 bg-slate-50 px-3 focus-within:border-indigo-500 dark:border-slate-700 dark:bg-slate-950">
              <span className="select-none text-sm font-medium text-slate-400">@</span>
              <input
                type="text"
                placeholder="alex_dev"
                value={username}
                onChange={(e) => setUsername(e.target.value.replace(/\s+/g, '_').toLowerCase())}
                className="w-full bg-transparent py-3 pl-1 text-slate-900 outline-none dark:text-white"
              />
            </div>

            {/* Email */}
            <label className="mt-5 block text-sm text-slate-600 dark:text-slate-300">Email</label>
            <input
              type="email"
              placeholder="you@example.com"
              value={email}
              onChange={(e) => setEmail(e.target.value)}
              className="mt-2 w-full rounded-lg border border-slate-200 bg-slate-50 p-3 text-slate-900 outline-none focus:border-indigo-500 dark:border-slate-700 dark:bg-slate-950 dark:text-white"
            />

            {/* Target Role */}
            <label className="mt-5 block text-sm text-slate-600 dark:text-slate-300">Target Role</label>
            <select
              value={targetRole}
              onChange={(e) => setTargetRole(e.target.value)}
              className="mt-2 w-full rounded-lg border border-slate-200 bg-slate-50 p-3 text-slate-900 outline-none focus:border-indigo-500 dark:border-slate-700 dark:bg-slate-950 dark:text-white"
            >
              <option value="" className="bg-slate-950">Select your target role</option>
              <option value="Software Developer" className="bg-slate-950">Software Developer</option>
              <option value="Mechanical Engineer" className="bg-slate-950">Mechanical Engineer</option>
              <option value="Chartered Accountant" className="bg-slate-950">Chartered Accountant</option>
              <option value="Sales" className="bg-slate-950">Sales</option>
            </select>

            {/* Password */}
            <div className="mt-5 flex items-center justify-between">
              <label className="text-sm text-slate-600 dark:text-slate-300">Password</label>
              <button
                type="button"
                onClick={() => setShowPassword(!showPassword)}
                className="text-sm text-slate-500 hover:text-slate-900 dark:text-slate-400 dark:hover:text-white"
              >
                {showPassword ? 'Hide' : 'Show'}
              </button>
            </div>

            <input
              type={showPassword ? 'text' : 'password'}
              placeholder="Create a password"
              value={password}
              onChange={(e) => setPassword(e.target.value)}
              className="mt-2 w-full rounded-lg border border-slate-200 bg-slate-50 p-3 text-slate-900 outline-none focus:border-indigo-500 dark:border-slate-700 dark:bg-slate-950 dark:text-white"
            />

            {/* Password Requirements */}
            <div className="mt-2.5 flex flex-wrap gap-2 text-xs">
              <span
                className={`rounded-md px-2 py-1 font-medium transition ${
                  hasMinLength
                    ? 'bg-emerald-50 text-emerald-700 dark:bg-emerald-950/40 dark:text-emerald-300'
                    : 'bg-slate-100 text-slate-500 dark:bg-slate-800 dark:text-slate-400'
                }`}
              >
                {hasMinLength ? '✓' : '•'} At least 8 characters
              </span>
              <span
                className={`rounded-md px-2 py-1 font-medium transition ${
                  hasSpecial
                    ? 'bg-emerald-50 text-emerald-700 dark:bg-emerald-950/40 dark:text-emerald-300'
                    : 'bg-slate-100 text-slate-500 dark:bg-slate-800 dark:text-slate-400'
                }`}
              >
                {hasSpecial ? '✓' : '•'} Special symbol (*, @, #, $, !)
              </span>
            </div>

            {/* Password Strength */}
            {passwordStrength && (
              <p className={`mt-2 text-xs font-semibold ${strengthClass}`}>
                Strength: {passwordStrength}
              </p>
            )}

            {/* Confirm Password */}
            <div className="mt-5 flex items-center justify-between">
              <label className="text-sm text-slate-600 dark:text-slate-300">Confirm Password</label>
              <button
                type="button"
                onClick={() => setShowConfirmPassword(!showConfirmPassword)}
                className="text-sm text-slate-500 hover:text-slate-900 dark:text-slate-400 dark:hover:text-white"
              >
                {showConfirmPassword ? 'Hide' : 'Show'}
              </button>
            </div>

            <input
              type={showConfirmPassword ? 'text' : 'password'}
              placeholder="Confirm your password"
              value={confirmPassword}
              onChange={(e) => setConfirmPassword(e.target.value)}
              onKeyDown={(e) => {
                if (e.key === 'Enter' && !loading) handleSignup()
              }}
              className="mt-2 w-full rounded-lg border border-slate-200 bg-slate-50 p-3 text-slate-900 outline-none focus:border-indigo-500 dark:border-slate-700 dark:bg-slate-950 dark:text-white"
            />

            {error && (
              <div className="mt-4 rounded-xl border border-red-200 bg-red-50 p-3 text-sm text-red-600 dark:border-red-900/50 dark:bg-red-950/30 dark:text-red-400">
                {error}
              </div>
            )}

            {success && (
              <div className="mt-4 rounded-xl border border-emerald-200 bg-emerald-50 p-3 text-sm text-emerald-600 dark:border-emerald-900/50 dark:bg-emerald-950/30 dark:text-emerald-400">
                {success}
              </div>
            )}

            <button
              onClick={handleSignup}
              disabled={loading}
              className="mt-6 w-full rounded-xl bg-slate-900 py-3 font-semibold text-white transition hover:bg-slate-800 disabled:opacity-60 dark:bg-white dark:text-slate-950 dark:hover:bg-slate-200"
            >
              {loading ? 'Creating Account...' : 'Create Account'}
            </button>

            <p className="mt-6 text-center text-sm text-slate-500 dark:text-slate-400">
              Already have an account?{' '}
              <Link to="/login" className="font-medium text-slate-900 hover:underline dark:text-white">
                Login
              </Link>
            </p>
          </div>
        </div>
      </div>
    </div>
  )
}

export default Signup
