import { useEffect, useState } from 'react'
import { Link, useNavigate, useParams } from 'react-router-dom'
import Navbar from '../components/Navbar'
import SidebarLayout from '../components/SidebarLayout'
import { API_BASE } from '../utils/api'
import { getRoleDisplayName } from '../utils/roles'

interface RolePracticeSummary {
  role: string
  count: number
  averageScore: number
  bestScore: number
  lastPracticedAt?: string | null
}

interface CandidateInterviewSummary {
  id?: string
  role: string
  difficulty: string
  interviewType: string
  overallScore: number
  questionCount: number
  createdAt?: string | null
}

interface CandidateProfileData {
  id: string
  username: string
  name: string
  targetRole?: string
  hasProfileImage?: boolean
  currentStreak: number
  longestStreak: number
  totalCheckIns: number
  totalInterviews: number
  averageScore: number
  bestScore: number
  rolesPracticed: RolePracticeSummary[]
  interviews: CandidateInterviewSummary[]
}

function CandidateProfile() {
  const { identifier } = useParams<{ identifier: string }>()
  const navigate = useNavigate()
  const isAuthenticated = Boolean(localStorage.getItem('token'))

  const [profile, setProfile] = useState<CandidateProfileData | null>(null)
  const [loading, setLoading] = useState(true)
  const [notFound, setNotFound] = useState(false)
  const [error, setError] = useState('')

  useEffect(() => {
    if (!identifier) {
      setNotFound(true)
      setLoading(false)
      return
    }

    let cancelled = false
    const loadProfile = async () => {
      setLoading(true)
      setNotFound(false)
      setError('')

      try {
        const res = await fetch(
          `${API_BASE}/api/candidates/${encodeURIComponent(identifier)}`
        )
        if (res.status === 404) {
          if (!cancelled) setNotFound(true)
          return
        }
        if (!res.ok) {
          throw new Error('Failed to load candidate profile')
        }
        const data: CandidateProfileData = await res.json()
        if (!cancelled) setProfile(data)
      } catch (err: unknown) {
        if (!cancelled) {
          setError(err instanceof Error ? err.message : 'Unable to load candidate profile.')
        }
      } finally {
        if (!cancelled) setLoading(false)
      }
    }

    loadProfile()
    return () => {
      cancelled = true
    }
  }, [identifier])

  const formatDate = (value?: string | null) => {
    if (!value) return 'Recently'
    return new Date(value).toLocaleDateString('en-IN', {
      day: 'numeric',
      month: 'short',
      year: 'numeric',
    })
  }

  const content = (
    <main className="mx-auto max-w-6xl px-6 py-10">
      <button
        type="button"
        onClick={() => navigate(-1)}
        className="text-sm font-medium text-slate-500 transition hover:text-slate-900 dark:text-slate-400 dark:hover:text-white"
      >
        ← Back
      </button>

      {loading ? (
        <div className="flex items-center justify-center py-24">
          <div className="h-8 w-8 animate-spin rounded-full border-2 border-slate-300 border-t-indigo-600" />
          <p className="ml-3 text-sm text-slate-500 dark:text-slate-400">
            Loading candidate profile…
          </p>
        </div>
      ) : notFound ? (
        <div className="mt-10 rounded-xl border border-slate-200 bg-white p-10 text-center shadow-sm dark:border-slate-800 dark:bg-slate-900">
          <h1 className="text-2xl font-bold text-slate-900 dark:text-white">
            Candidate not found
          </h1>
          <p className="mt-2 text-sm text-slate-500 dark:text-slate-400">
            No candidate matched “@{identifier}”. Try searching by name or username in the navbar.
          </p>
          <Link
            to={isAuthenticated ? '/dashboard' : '/'}
            className="mt-6 inline-block rounded-lg bg-indigo-600 px-5 py-2.5 text-sm font-semibold text-white transition hover:bg-indigo-700"
          >
            {isAuthenticated ? 'Go to Dashboard' : 'Go Home'}
          </Link>
        </div>
      ) : error ? (
        <div className="mt-10 rounded-xl border border-red-200 bg-red-50 p-6 text-sm text-red-600 dark:border-red-900/50 dark:bg-red-950/30 dark:text-red-400">
          {error}
        </div>
      ) : profile ? (
        <>
          {/* CANDIDATE HEADER */}
          <div className="mt-6 rounded-xl border border-slate-200 bg-white p-6 shadow-sm dark:border-slate-800 dark:bg-slate-900">
            <div className="flex flex-col gap-6 sm:flex-row sm:items-center sm:justify-between">
              <div className="flex items-center gap-4">
                {profile.hasProfileImage ? (
                  <img
                    src={`${API_BASE}/api/candidates/${encodeURIComponent(profile.id)}/image`}
                    alt={profile.name || profile.username}
                    className="h-20 w-20 rounded-full border border-slate-200 object-cover dark:border-slate-700"
                  />
                ) : (
                  <div className="flex h-20 w-20 items-center justify-center rounded-full bg-indigo-50 text-2xl font-bold text-indigo-600 dark:bg-indigo-500/15 dark:text-indigo-300">
                    {(profile.name || profile.username || '?').charAt(0).toUpperCase()}
                  </div>
                )}

                <div>
                  <div className="flex flex-wrap items-center gap-2.5">
                    <h1 className="text-2xl font-bold tracking-tight text-slate-900 dark:text-white">
                      {profile.name || profile.username}
                    </h1>
                    <span className="rounded-md bg-indigo-50 px-2.5 py-1 text-xs font-semibold text-indigo-600 dark:bg-indigo-500/15 dark:text-indigo-300">
                      @{profile.username}
                    </span>
                  </div>

                  <p className="mt-1.5 text-sm text-slate-500 dark:text-slate-400">
                    Target Role:{' '}
                    <span className="font-semibold text-slate-800 dark:text-slate-200">
                      {getRoleDisplayName(profile.targetRole)}
                    </span>
                  </p>
                </div>
              </div>

              <div className="flex items-center gap-3 self-start rounded-xl border border-amber-200 bg-amber-50/70 px-4 py-3 dark:border-amber-500/30 dark:bg-amber-500/10 sm:self-center">
                <span className="text-2xl" aria-hidden="true">🔥</span>
                <div>
                  <p className="text-xs font-semibold uppercase tracking-wide text-amber-700 dark:text-amber-300">
                    Daily Streak
                  </p>
                  <p className="text-lg font-bold text-slate-900 dark:text-white">
                    {profile.currentStreak} {profile.currentStreak === 1 ? 'day' : 'days'}
                  </p>
                  <p className="text-[11px] text-slate-500 dark:text-slate-400">
                    Best {profile.longestStreak}d • {profile.totalCheckIns} check-ins
                  </p>
                </div>
              </div>
            </div>
          </div>

          {/* KEY STATS */}
          <div className="mt-6 grid gap-5 sm:grid-cols-3">
            <div className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm dark:border-slate-800 dark:bg-slate-900">
              <p className="text-sm text-slate-500 dark:text-slate-400">Completed Interviews</p>
              <p className="mt-2 text-3xl font-bold text-slate-900 dark:text-white">
                {profile.totalInterviews}
              </p>
              <p className="mt-1 text-xs text-slate-400">Across {profile.rolesPracticed.length} role(s)</p>
            </div>

            <div className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm dark:border-slate-800 dark:bg-slate-900">
              <p className="text-sm text-slate-500 dark:text-slate-400">Average Score</p>
              <p className="mt-2 text-3xl font-bold text-slate-900 dark:text-white">
                {profile.totalInterviews > 0 ? `${profile.averageScore}/10` : '--'}
              </p>
              <p className="mt-1 text-xs text-slate-400">Overall interview performance</p>
            </div>

            <div className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm dark:border-slate-800 dark:bg-slate-900">
              <p className="text-sm text-slate-500 dark:text-slate-400">Best Score</p>
              <p className="mt-2 text-3xl font-bold text-indigo-600 dark:text-indigo-400">
                {profile.totalInterviews > 0 ? `${profile.bestScore}/10` : '--'}
              </p>
              <p className="mt-1 text-xs text-slate-400">Highest rated session</p>
            </div>
          </div>

          {/* ROLES PRACTICED */}
          <div className="mt-8 rounded-xl border border-slate-200 bg-white p-6 shadow-sm dark:border-slate-800 dark:bg-slate-900">
            <h2 className="text-lg font-semibold text-slate-900 dark:text-white">
              Interview Roles & Performance
            </h2>
            <p className="mt-1 text-sm text-slate-500 dark:text-slate-400">
              Roles in which @{profile.username} has been practicing and performing interviews.
            </p>

            {profile.rolesPracticed.length === 0 ? (
              <p className="mt-6 text-sm text-slate-500 dark:text-slate-400">
                No interviews completed yet.
              </p>
            ) : (
              <div className="mt-5 grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
                {profile.rolesPracticed.map((roleItem) => (
                  <div
                    key={roleItem.role}
                    className="rounded-xl border border-slate-200 bg-slate-50/70 p-4 dark:border-slate-800 dark:bg-slate-950/60"
                  >
                    <div className="flex items-center justify-between gap-2">
                      <h3 className="font-semibold text-slate-900 dark:text-white">
                        {getRoleDisplayName(roleItem.role)}
                      </h3>
                      <span className="rounded-full bg-indigo-50 px-2.5 py-0.5 text-xs font-semibold text-indigo-600 dark:bg-indigo-500/15 dark:text-indigo-300">
                        {roleItem.count} {roleItem.count === 1 ? 'session' : 'sessions'}
                      </span>
                    </div>

                    <div className="mt-3 flex items-center justify-between text-xs text-slate-500 dark:text-slate-400">
                      <span>Avg: <strong className="text-slate-800 dark:text-slate-200">{roleItem.averageScore}/10</strong></span>
                      <span>Best: <strong className="text-emerald-600 dark:text-emerald-400">{roleItem.bestScore}/10</strong></span>
                    </div>

                    <p className="mt-2 text-[11px] text-slate-400">
                      Last practiced: {formatDate(roleItem.lastPracticedAt)}
                    </p>
                  </div>
                ))}
              </div>
            )}
          </div>

          {/* COMPLETED INTERVIEWS */}
          <div className="mt-8 rounded-xl border border-slate-200 bg-white shadow-sm dark:border-slate-800 dark:bg-slate-900">
            <div className="border-b border-slate-100 px-6 py-5 dark:border-slate-800">
              <h2 className="font-semibold text-slate-900 dark:text-white">
                Completed Interviews
              </h2>
            </div>

            {profile.interviews.length === 0 ? (
              <div className="px-6 py-12 text-center text-sm text-slate-500 dark:text-slate-400">
                @{profile.username} hasn&apos;t completed any recorded interviews yet.
              </div>
            ) : (
              <div className="divide-y divide-slate-100 dark:divide-slate-800">
                {profile.interviews.map((interview, index) => (
                  <div
                    key={interview.id || index}
                    className="flex flex-col gap-3 px-6 py-4 sm:flex-row sm:items-center sm:justify-between"
                  >
                    <div>
                      <h3 className="font-semibold text-slate-900 dark:text-white">
                        {getRoleDisplayName(interview.role)} Interview
                      </h3>
                      <p className="mt-0.5 text-sm text-slate-500 dark:text-slate-400">
                        {interview.interviewType} • {interview.difficulty}
                      </p>
                      <p className="mt-0.5 text-xs text-slate-400">
                        {interview.questionCount} Questions • {formatDate(interview.createdAt)}
                      </p>
                    </div>

                    <div className="text-left sm:text-right">
                      <p className="text-xs text-slate-400">Score</p>
                      <p className="text-xl font-bold text-indigo-600 dark:text-indigo-400">
                        {interview.overallScore}/10
                      </p>
                    </div>
                  </div>
                ))}
              </div>
            )}
          </div>
        </>
      ) : null}
    </main>
  )

  if (isAuthenticated) {
    return <SidebarLayout>{content}</SidebarLayout>
  }

  return (
    <div className="min-h-screen bg-slate-50 text-slate-900 transition-colors dark:bg-slate-950 dark:text-white">
      <Navbar />
      {content}
    </div>
  )
}

export default CandidateProfile
