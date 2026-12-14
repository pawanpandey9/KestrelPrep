import { useEffect, useState } from 'react'
import { apiFetch } from '../utils/api'

export interface StreakDay {
  date: string
  label: string
  checkedIn: boolean
  isToday: boolean
}

export interface StreakStatus {
  currentStreak: number
  longestStreak: number
  checkedInToday: boolean
  alreadyCheckedIn?: boolean
  lastCheckInDate?: string | null
  totalCheckIns: number
  recentDays: StreakDay[]
}

interface DailyStreakCardProps {
  initialStreak?: StreakStatus | null
  compact?: boolean
}

function getBrowserTimeZone(): string {
  try {
    return Intl.DateTimeFormat().resolvedOptions().timeZone || 'UTC'
  } catch {
    return 'UTC'
  }
}

function DailyStreakCard({ initialStreak = null, compact = false }: DailyStreakCardProps) {
  const [streak, setStreak] = useState<StreakStatus | null>(initialStreak)
  const [loading, setLoading] = useState(!initialStreak)
  const [checkingIn, setCheckingIn] = useState(false)
  const [feedback, setFeedback] = useState<string | null>(null)
  const [error, setError] = useState<string | null>(null)

  useEffect(() => {
    if (initialStreak) {
      setStreak(initialStreak)
      setLoading(false)
      return
    }

    const token = localStorage.getItem('token')
    if (!token) {
      setLoading(false)
      return
    }

    const tz = encodeURIComponent(getBrowserTimeZone())
    const fetchStreak = async () => {
      try {
        const res = await apiFetch(`/api/profile/streak?tz=${tz}`)
        if (res.ok) {
          const data: StreakStatus = await res.json()
          setStreak(data)
        }
      } catch {
        // non-critical
      } finally {
        setLoading(false)
      }
    }

    fetchStreak()
  }, [initialStreak])

  const handleCheckIn = async () => {
    if (checkingIn || streak?.checkedInToday) return
    setCheckingIn(true)
    setError(null)
    setFeedback(null)

    try {
      const tz = getBrowserTimeZone()
      const res = await apiFetch(`/api/profile/check-in?tz=${encodeURIComponent(tz)}`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ timeZone: tz }),
      })

      if (!res.ok) {
        const err = await res.json().catch(() => ({}))
        throw new Error(err.error || 'Could not record daily check-in')
      }

      const data: StreakStatus = await res.json()
      setStreak(data)
      setFeedback(
        data.alreadyCheckedIn
          ? 'Already checked in today!'
          : `Check-in recorded! ${data.currentStreak}-day streak active.`
      )
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : 'Check-in failed')
    } finally {
      setCheckingIn(false)
    }
  }

  const currentStreak = streak?.currentStreak ?? 0
  const longestStreak = streak?.longestStreak ?? 0
  const totalCheckIns = streak?.totalCheckIns ?? 0
  const checkedInToday = streak?.checkedInToday ?? false
  const recentDays = streak?.recentDays ?? []

  return (
    <div className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm dark:border-slate-800 dark:bg-slate-900">
      <div className="flex flex-col gap-4 sm:flex-row sm:items-center sm:justify-between">
        <div className="flex items-center gap-4">
          <div
            className={`flex h-12 w-12 shrink-0 items-center justify-center rounded-xl border text-2xl ${
              checkedInToday
                ? 'border-amber-200 bg-amber-50 text-amber-600 dark:border-amber-500/30 dark:bg-amber-500/10 dark:text-amber-400'
                : 'border-slate-200 bg-slate-50 text-slate-400 dark:border-slate-700 dark:bg-slate-800 dark:text-slate-400'
            }`}
            aria-hidden="true"
          >
            🔥
          </div>

          <div>
            <div className="flex flex-wrap items-center gap-2">
              <p className="text-xs font-semibold uppercase tracking-wide text-slate-400">
                Daily Check-In Streak
              </p>
              {!loading && (
                <span
                  className={`rounded-full px-2.5 py-0.5 text-[11px] font-semibold ${
                    checkedInToday
                      ? 'bg-emerald-50 text-emerald-700 dark:bg-emerald-950/50 dark:text-emerald-300'
                      : 'bg-amber-50 text-amber-700 dark:bg-amber-950/50 dark:text-amber-300'
                  }`}
                >
                  {checkedInToday ? 'Checked in today' : 'Pending today'}
                </span>
              )}
            </div>

            <div className="mt-1 flex items-baseline gap-3">
              <p className="text-2xl font-bold tracking-tight text-slate-900 dark:text-white">
                {loading ? '—' : `${currentStreak} ${currentStreak === 1 ? 'day' : 'days'}`}
              </p>
              {!loading && (
                <span className="text-xs text-slate-500 dark:text-slate-400">
                  Best: <strong className="text-slate-700 dark:text-slate-200">{longestStreak}d</strong> • Total:{' '}
                  <strong className="text-slate-700 dark:text-slate-200">{totalCheckIns}</strong>
                </span>
              )}
            </div>
          </div>
        </div>

        <button
          type="button"
          onClick={handleCheckIn}
          disabled={loading || checkingIn || checkedInToday}
          className={`inline-flex shrink-0 items-center justify-center gap-2 rounded-lg px-4 py-2.5 text-sm font-semibold transition ${
            checkedInToday
              ? 'cursor-default border border-emerald-200 bg-emerald-50 text-emerald-700 dark:border-emerald-800/60 dark:bg-emerald-950/30 dark:text-emerald-300'
              : 'bg-indigo-600 text-white shadow-sm hover:bg-indigo-700 disabled:opacity-60'
          }`}
        >
          {checkingIn ? (
            <>
              <span className="h-4 w-4 animate-spin rounded-full border-2 border-white/40 border-t-white" />
              Checking in…
            </>
          ) : checkedInToday ? (
            <>
              <span>✓</span>
              Checked In Today
            </>
          ) : (
            <>
              <span>⚡</span>
              Daily Check-In
            </>
          )}
        </button>
      </div>

      {/* 7-day rolling tracker */}
      {!compact && recentDays.length > 0 && (
        <div className="mt-5 border-t border-slate-100 pt-4 dark:border-slate-800">
          <div className="grid grid-cols-7 gap-2">
            {recentDays.map((day) => (
              <div
                key={day.date}
                title={day.date}
                className={`flex flex-col items-center rounded-lg border px-1.5 py-2 text-center transition ${
                  day.checkedIn
                    ? 'border-amber-200 bg-amber-50/80 dark:border-amber-500/30 dark:bg-amber-500/10'
                    : day.isToday
                      ? 'border-indigo-300 bg-indigo-50/50 dark:border-indigo-500/40 dark:bg-indigo-500/10'
                      : 'border-slate-100 bg-slate-50 dark:border-slate-800 dark:bg-slate-950/50'
                }`}
              >
                <span className="text-[11px] font-medium text-slate-500 dark:text-slate-400">
                  {day.label}
                </span>
                <span
                  className={`mt-1.5 flex h-6 w-6 items-center justify-center rounded-full text-xs font-bold ${
                    day.checkedIn
                      ? 'bg-amber-500 text-white'
                      : day.isToday
                        ? 'border border-dashed border-indigo-400 text-indigo-500 dark:text-indigo-300'
                        : 'bg-slate-200/70 text-slate-400 dark:bg-slate-800 dark:text-slate-500'
                  }`}
                >
                  {day.checkedIn ? '✓' : '·'}
                </span>
                {day.isToday && (
                  <span className="mt-1 text-[9px] font-semibold uppercase tracking-wider text-indigo-600 dark:text-indigo-400">
                    Today
                  </span>
                )}
              </div>
            ))}
          </div>
        </div>
      )}

      {feedback && (
        <p className="mt-3 text-xs font-medium text-emerald-600 dark:text-emerald-400">
          {feedback}
        </p>
      )}
      {error && (
        <p className="mt-3 text-xs font-medium text-red-600 dark:text-red-400">
          {error}
        </p>
      )}
    </div>
  )
}

export default DailyStreakCard
