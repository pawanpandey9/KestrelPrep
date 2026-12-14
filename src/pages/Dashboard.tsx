
import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import SidebarLayout from '../components/SidebarLayout'
import DailyStreakCard, { type StreakStatus } from '../components/DailyStreakCard'
import { apiFetch } from '../utils/api'
import { getRoleDisplayName } from '../utils/roles'

interface Interview {
  id?: string
  userEmail: string
  role: string
  difficulty: string
  interviewType: string
  questions: {
    question: string
    answer: string
    score: number
    feedback: string
    strengths: string[]
    improvements: string[]
  }[]
  overallScore: number
  createdAt?: string
}

function Dashboard() {
  const savedUser = localStorage.getItem('user')
  const user = savedUser ? JSON.parse(savedUser) : null
  const token = localStorage.getItem('token') || ''

  const [profileImage, setProfileImage] = useState('')
  const [resumeName, setResumeName] = useState('')
  const [username, setUsername] = useState<string>(user?.username || '')
  const [initialStreak, setInitialStreak] = useState<StreakStatus | null>(null)

  // Fetch profile image, username, streak and resume name from backend on mount
  useEffect(() => {
    if (!token) return

    const fetchProfileMeta = async () => {
      try {
        let tz = 'UTC'
        try {
          tz = Intl.DateTimeFormat().resolvedOptions().timeZone || 'UTC'
        } catch {
          tz = 'UTC'
        }
        const metaRes = await apiFetch(`/api/profile/me?tz=${encodeURIComponent(tz)}`)
        if (!metaRes.ok) return
        const meta = await metaRes.json()

        setResumeName(meta.resumeName || '')
        if (meta.username) {
          setUsername(meta.username)
        }
        if (meta.streak) {
          setInitialStreak(meta.streak)
        }

        if (meta.profileImageId) {
          const imgRes = await apiFetch('/api/profile/image')
          if (imgRes.ok) {
            const blob = await imgRes.blob()
            setProfileImage(URL.createObjectURL(blob))
          }
        }
      } catch {
        // non-critical – silently fail, avatar placeholder will show
      }
    }

    fetchProfileMeta()
  }, [token])

  const [interviews, setInterviews] = useState<Interview[]>([])
  const [loadingInterviews, setLoadingInterviews] = useState(true)

  useEffect(() => {
    const fetchInterviews = async () => {
      if (!user?.email) {
        setLoadingInterviews(false)
        return
      }

      try {
        const response = await apiFetch(
          `/api/interviews?email=${encodeURIComponent(user.email)}`
        )

        if (!response.ok) {
          throw new Error('Failed to fetch interviews')
        }

        const data = await response.json()

        setInterviews(data)
      } catch (error) {
        console.error('Failed to load interviews:', error)
      } finally {
        setLoadingInterviews(false)
      }
    }

    fetchInterviews()
  }, [user?.email])

  const interviewCount = interviews.length

  const averageScore =
    interviewCount > 0
      ? (
          interviews.reduce(
            (total, interview) =>
              total + interview.overallScore,
            0
          ) / interviewCount
        ).toFixed(1)
      : '--'

  const bestScore =
    interviewCount > 0
      ? Math.max(
          ...interviews.map(
            (interview) => interview.overallScore
          )
        ).toFixed(1)
      : '--'

  const getRoleName = (role: string) => getRoleDisplayName(role)

  const formatDate = (date?: string) => {
    if (!date) return 'Recently'

    return new Date(date).toLocaleDateString('en-IN', {
      day: 'numeric',
      month: 'short',
      year: 'numeric',
    })
  }

  return (
    <SidebarLayout>
      <main className="mx-auto max-w-7xl px-6 py-10">

        {/* HEADER */}

        <div className="flex flex-col gap-6 md:flex-row md:items-center md:justify-between">

          <div>
            <p className="text-sm font-medium text-indigo-600 dark:text-indigo-400">
              Dashboard
            </p>

            <h1 className="mt-2 text-3xl font-bold tracking-tight md:text-4xl">
              Welcome back, {user?.name || 'User'}
            </h1>

            <p className="mt-2 text-slate-500 dark:text-slate-400">
              Continue preparing for your next interview.
            </p>
          </div>

          <Link
            to="/roles"
            className="w-fit rounded-lg bg-slate-900 px-5 py-3 text-sm font-semibold text-white transition hover:bg-slate-800 dark:bg-white dark:text-slate-900 dark:hover:bg-slate-200"
          >
            Start Interview
          </Link>

        </div>


        {/* DAILY CHECK-IN STREAK */}

        <div className="mt-8">
          <DailyStreakCard initialStreak={initialStreak} />
        </div>


        {/* PROFILE + INTERVIEW */}

        <div className="mt-8 grid gap-6 lg:grid-cols-3">

          {/* PROFILE CARD */}

          <div className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm dark:border-slate-800 dark:bg-slate-900">

            <div className="flex items-center gap-4">

              {profileImage ? (
                <img
                  src={profileImage}
                  alt="Profile"
                  className="h-16 w-16 rounded-full border border-slate-200 object-cover dark:border-slate-700"
                />
              ) : (
                <div className="flex h-16 w-16 items-center justify-center rounded-full bg-slate-100 text-2xl dark:bg-slate-800">
                  👤
                </div>
              )}

              <div className="min-w-0">

                <h2 className="truncate text-lg font-semibold">
                  {user?.name || 'User'}
                </h2>

                {username && (
                  <p className="truncate text-xs font-medium text-indigo-600 dark:text-indigo-400">
                    @{username}
                  </p>
                )}

                <p className="truncate text-sm text-slate-500 dark:text-slate-400">
                  {user?.email || ''}
                </p>

              </div>

            </div>

            <div className="mt-6 border-t border-slate-100 pt-5 dark:border-slate-800">

              <p className="text-xs font-medium uppercase tracking-wide text-slate-400">
                Target role
              </p>

              <p className="mt-2 font-medium">
                {user?.targetRole || 'Not selected'}
              </p>

            </div>

            <Link
              to="/profile"
              className="mt-6 block rounded-lg border border-slate-200 py-2.5 text-center text-sm font-medium text-slate-700 transition hover:bg-slate-50 dark:border-slate-700 dark:text-slate-300 dark:hover:bg-slate-800"
            >
              Edit Profile
            </Link>

          </div>


          {/* INTERVIEW CARD */}

          <div className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm dark:border-slate-800 dark:bg-slate-900 lg:col-span-2">

            <div className="flex items-start justify-between">

              <div>

                <p className="text-xs font-medium uppercase tracking-wide text-slate-400">
                  Interview preparation
                </p>

                <h2 className="mt-2 text-2xl font-bold">
                  Practice with KestrelPrep
                </h2>

                <p className="mt-3 max-w-xl text-sm leading-6 text-slate-500 dark:text-slate-400">
                  Practice technical interview questions based on your
                  selected role, difficulty and interview type.
                </p>

              </div>

              <div className="hidden h-10 w-10 items-center justify-center rounded-lg bg-indigo-50 text-indigo-600 dark:bg-indigo-500/10 dark:text-indigo-400 sm:flex">
                AI
              </div>

            </div>

            <div className="mt-7 flex flex-wrap gap-3">

              <span className="rounded-md bg-slate-100 px-3 py-1.5 text-xs font-medium text-slate-600 dark:bg-slate-800 dark:text-slate-300">
                Technical Questions
              </span>

              <span className="rounded-md bg-slate-100 px-3 py-1.5 text-xs font-medium text-slate-600 dark:bg-slate-800 dark:text-slate-300">
                AI Generated
              </span>

              <span className="rounded-md bg-slate-100 px-3 py-1.5 text-xs font-medium text-slate-600 dark:bg-slate-800 dark:text-slate-300">
                Role Based
              </span>

            </div>

            <Link
              to="/roles"
              className="mt-7 inline-flex rounded-lg bg-indigo-600 px-5 py-3 text-sm font-semibold text-white transition hover:bg-indigo-700"
            >
              Choose Interview Role
            </Link>

          </div>

        </div>


        {/* STATISTICS */}

        <div className="mt-8 grid gap-5 sm:grid-cols-3">

          <div className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm dark:border-slate-800 dark:bg-slate-900">

            <p className="text-sm text-slate-500 dark:text-slate-400">
              Interviews
            </p>

            <p className="mt-3 text-3xl font-bold">
              {loadingInterviews ? '...' : interviewCount}
            </p>

            <p className="mt-2 text-xs text-slate-400">
              Completed interviews
            </p>

          </div>


          <div className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm dark:border-slate-800 dark:bg-slate-900">

            <p className="text-sm text-slate-500 dark:text-slate-400">
              Average Score
            </p>

            <p className="mt-3 text-3xl font-bold">
              {loadingInterviews ? '...' : averageScore}
            </p>

            <p className="mt-2 text-xs text-slate-400">
              Your average performance
            </p>

          </div>


          <div className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm dark:border-slate-800 dark:bg-slate-900">

            <p className="text-sm text-slate-500 dark:text-slate-400">
              Best Score
            </p>

            <p className="mt-3 text-3xl font-bold">
              {loadingInterviews ? '...' : bestScore}
            </p>

            <p className="mt-2 text-xs text-slate-400">
              Your highest score
            </p>

          </div>

        </div>


        {/* RESUME */}

        <div className="mt-8 rounded-xl border border-slate-200 bg-white p-6 shadow-sm dark:border-slate-800 dark:bg-slate-900">

          <div className="flex flex-col gap-5 sm:flex-row sm:items-center sm:justify-between">

            <div>

              <p className="text-xs font-medium uppercase tracking-wide text-slate-400">
                Resume
              </p>

              {resumeName ? (
                <>
                  <p className="mt-2 font-medium">
                    {resumeName}
                  </p>

                  <p className="mt-1 text-sm text-emerald-600 dark:text-emerald-400">
                    Resume uploaded
                  </p>
                </>
              ) : (
                <>
                  <p className="mt-2 text-sm text-slate-500 dark:text-slate-400">
                    No resume uploaded yet.
                  </p>

                  <p className="mt-1 text-xs text-slate-400">
                    Upload your resume to personalize your interviews.
                  </p>
                </>
              )}

            </div>

            <Link
              to="/profile"
              className="w-fit rounded-lg border border-slate-200 px-5 py-2.5 text-sm font-medium text-slate-700 transition hover:bg-slate-50 dark:border-slate-700 dark:text-slate-300 dark:hover:bg-slate-800"
            >
              {resumeName ? 'Change Resume' : 'Upload Resume'}
            </Link>

          </div>

        </div>


        {/* RECENT ACTIVITY */}

        <div className="mt-8 rounded-xl border border-slate-200 bg-white shadow-sm dark:border-slate-800 dark:bg-slate-900">

          <div className="border-b border-slate-100 px-6 py-5 dark:border-slate-800">

            <h2 className="font-semibold">
              Recent Activity
            </h2>

          </div>

          {loadingInterviews ? (

            <div className="px-6 py-12 text-center">

              <div className="mx-auto h-6 w-6 animate-spin rounded-full border-2 border-slate-300 border-t-indigo-600" />

              <p className="mt-3 text-sm text-slate-500 dark:text-slate-400">
                Loading your interviews...
              </p>

            </div>

          ) : interviews.length === 0 ? (

            <div className="px-6 py-12 text-center">

              <p className="text-sm text-slate-500 dark:text-slate-400">
                No interviews completed yet.
              </p>

              <Link
                to="/roles"
                className="mt-4 inline-block text-sm font-medium text-indigo-600 hover:text-indigo-700 dark:text-indigo-400"
              >
                Start your first interview →
              </Link>

            </div>

          ) : (

            <div className="divide-y divide-slate-100 dark:divide-slate-800">

              {interviews.slice(0, 5).map((interview, index) => (

                <div
                  key={interview.id || index}
                  className="flex flex-col gap-4 px-6 py-5 sm:flex-row sm:items-center sm:justify-between"
                >

                  <div>

                    <h3 className="font-semibold">
                      {getRoleName(interview.role)} Interview
                    </h3>

                    <p className="mt-1 text-sm text-slate-500 dark:text-slate-400">
                      {interview.interviewType} • {interview.difficulty}
                    </p>

                    <p className="mt-1 text-xs text-slate-400">
                      {interview.questions?.length || 0} Questions •{' '}
                      {formatDate(interview.createdAt)}
                    </p>

                  </div>

                  <div className="flex items-center gap-4">

                    <div className="text-right">

                      <p className="text-xs text-slate-400">
                        Score
                      </p>

                      <p className="text-xl font-bold text-indigo-600 dark:text-indigo-400">
                        {interview.overallScore}/10
                      </p>

                    </div>

                  </div>

                </div>

              ))}

            </div>

          )}

        </div>

      </main>
    </SidebarLayout>
  )
}

export default Dashboard

