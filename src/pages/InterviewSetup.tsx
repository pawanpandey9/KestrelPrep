import { useEffect, useState } from 'react'
import { useLocation, useNavigate } from 'react-router-dom'
import SidebarLayout from '../components/SidebarLayout'
import CandidateMediaPreview from '../components/CandidateMediaPreview'
import useMediaProctor from '../hooks/useMediaProctor'

function InterviewSetup() {
  const location = useLocation()
  const navigate = useNavigate()

  const role = location.state?.role || 'tech'
  const roleName = location.state?.roleName || 'Technology'

  const [difficulty, setDifficulty] = useState('Medium')
  const [interviewType, setInterviewType] = useState('Technical')

  const {
    stream,
    isChecking,
    hasAccess,
    cameraActive,
    micActive,
    micLevel,
    error: mediaError,
    requestAccess,
    stopMedia,
  } = useMediaProctor({ enforceActive: false })

  useEffect(() => {
    requestAccess()
  }, [requestAccess])

  const handleStartInterview = async () => {
    if (!hasAccess) {
      const granted = await requestAccess()
      if (!granted) return
    }

    stopMedia()
    navigate('/interview', {
      state: {
        role,
        roleName,
        difficulty,
        interviewType,
      },
    })
  }

  return (
    <SidebarLayout>
      <main className="mx-auto max-w-4xl px-6 py-10">

        {/* BACK */}

        <button
          onClick={() => {
            stopMedia()
            navigate('/roles')
          }}
          className="text-sm font-medium text-slate-500 transition hover:text-slate-900 dark:text-slate-400 dark:hover:text-white"
        >
          ← Back to roles
        </button>


        {/* HEADER */}

        <div className="mt-8">

          <p className="text-sm font-medium text-indigo-600 dark:text-indigo-400">
            Interview setup
          </p>

          <h1 className="mt-2 text-3xl font-bold tracking-tight md:text-4xl">
            Configure your interview
          </h1>

          <p className="mt-3 max-w-2xl text-slate-500 dark:text-slate-400">
            Choose how you want your interview to be conducted before
            starting the practice session.
          </p>

        </div>


        {/* SELECTED ROLE */}

        <div className="mt-8 rounded-xl border border-indigo-200 bg-indigo-50 p-5 dark:border-indigo-500/20 dark:bg-indigo-500/10">

          <p className="text-xs font-medium uppercase tracking-wide text-indigo-600 dark:text-indigo-400">
            Selected role
          </p>

          <div className="mt-2 flex items-center justify-between gap-4">

            <div>

              <h2 className="text-lg font-semibold">
                {roleName}
              </h2>

              <p className="mt-1 text-sm text-slate-500 dark:text-slate-400">
                Questions will be generated for this role.
              </p>

            </div>

            <button
              onClick={() => {
                stopMedia()
                navigate('/roles')
              }}
              className="rounded-lg border border-indigo-200 bg-white px-4 py-2 text-sm font-medium text-indigo-600 transition hover:bg-indigo-50 dark:border-indigo-500/30 dark:bg-slate-900 dark:text-indigo-400 dark:hover:bg-indigo-500/10"
            >
              Change
            </button>

          </div>

        </div>


        {/* SETUP CARD */}

        <div className="mt-6 rounded-xl border border-slate-200 bg-white shadow-sm dark:border-slate-800 dark:bg-slate-900">

          {/* DIFFICULTY */}

          <div className="border-b border-slate-100 p-6 dark:border-slate-800">

            <div>

              <h2 className="font-semibold">
                Difficulty
              </h2>

              <p className="mt-1 text-sm text-slate-500 dark:text-slate-400">
                Choose the level of questions you want to practice.
              </p>

            </div>

            <div className="mt-5 grid gap-3 sm:grid-cols-3">

              {['Easy', 'Medium', 'Hard'].map((level) => (

                <button
                  key={level}
                  type="button"
                  onClick={() => setDifficulty(level)}
                  className={`rounded-lg border px-4 py-4 text-left transition ${
                    difficulty === level
                      ? 'border-indigo-500 bg-indigo-50 text-indigo-700 dark:border-indigo-500 dark:bg-indigo-500/10 dark:text-indigo-400'
                      : 'border-slate-200 bg-white text-slate-700 hover:border-slate-300 hover:bg-slate-50 dark:border-slate-700 dark:bg-slate-900 dark:text-slate-300 dark:hover:bg-slate-800'
                  }`}
                >

                  <p className="font-semibold">
                    {level}
                  </p>

                  <p className="mt-1 text-xs text-slate-500 dark:text-slate-400">

                    {level === 'Easy' &&
                      'Fundamental questions'}

                    {level === 'Medium' &&
                      'Intermediate questions'}

                    {level === 'Hard' &&
                      'Advanced questions'}

                  </p>

                </button>

              ))}

            </div>

          </div>


          {/* INTERVIEW TYPE */}

          <div className="p-6">

            <div>

              <h2 className="font-semibold">
                Interview type
              </h2>

              <p className="mt-1 text-sm text-slate-500 dark:text-slate-400">
                Select the type of interview you want to simulate.
              </p>

            </div>

            <div className="mt-5 grid gap-3 sm:grid-cols-3">

              {[
                {
                  name: 'Technical',
                  description: 'Skills and technical knowledge',
                },
                {
                  name: 'Behavioral',
                  description: 'Communication and situations',
                },
                {
                  name: 'Mixed',
                  description: 'Technical + behavioral',
                },
              ].map((type) => (

                <button
                  key={type.name}
                  type="button"
                  onClick={() => setInterviewType(type.name)}
                  className={`rounded-lg border px-4 py-4 text-left transition ${
                    interviewType === type.name
                      ? 'border-indigo-500 bg-indigo-50 text-indigo-700 dark:border-indigo-500 dark:bg-indigo-500/10 dark:text-indigo-400'
                      : 'border-slate-200 bg-white text-slate-700 hover:border-slate-300 hover:bg-slate-50 dark:border-slate-700 dark:bg-slate-900 dark:text-slate-300 dark:hover:bg-slate-800'
                  }`}
                >

                  <p className="font-semibold">
                    {type.name}
                  </p>

                  <p className="mt-1 text-xs text-slate-500 dark:text-slate-400">
                    {type.description}
                  </p>

                </button>

              ))}

            </div>

          </div>

        </div>


        {/* CONFIGURATION BADGES */}
        <div className="mt-6 flex flex-wrap items-center gap-3">
          <div className="flex items-center gap-2 rounded-xl border border-blue-200 bg-blue-50/60 px-3 py-2 text-xs font-semibold text-blue-700 dark:border-blue-900/60 dark:bg-blue-950/40 dark:text-blue-300">
            <span className="h-2 w-2 rounded-full bg-blue-500 animate-pulse" />
            <span>Avatar Style: 3D Holographic</span>
          </div>
          <div className="flex items-center gap-2 rounded-xl border border-indigo-200 bg-indigo-50/60 px-3 py-2 text-xs font-semibold text-indigo-700 dark:border-indigo-900/60 dark:bg-indigo-950/40 dark:text-indigo-300">
            <span className="h-2 w-2 rounded-full bg-indigo-500" />
            <span>Voice: External</span>
          </div>
          <div className="flex items-center gap-2 rounded-xl border border-emerald-200 bg-emerald-50/60 px-3 py-2 text-xs font-semibold text-emerald-700 dark:border-emerald-900/60 dark:bg-emerald-950/40 dark:text-emerald-300">
            <span className="h-2 w-2 rounded-full bg-emerald-500" />
            <span>Code Compiler: Built-in</span>
          </div>
          <div className="flex items-center gap-2 rounded-xl border border-amber-200 bg-amber-50/60 px-3 py-2 text-xs font-semibold text-amber-700 dark:border-amber-900/60 dark:bg-amber-950/40 dark:text-amber-300">
            <span className="h-2 w-2 rounded-full bg-amber-500" />
            <span>Camera &amp; Mic: Required</span>
          </div>
        </div>

        {/* SUMMARY */}

        <div className="mt-6 rounded-xl border border-slate-200 bg-white p-6 shadow-sm dark:border-slate-800 dark:bg-slate-900">

          <p className="text-xs font-medium uppercase tracking-wide text-slate-400">
            Interview summary
          </p>

          <div className="mt-4 grid gap-4 sm:grid-cols-3">

            <div>
              <p className="text-xs text-slate-400">
                Role
              </p>

              <p className="mt-1 text-sm font-semibold">
                {roleName}
              </p>
            </div>

            <div>
              <p className="text-xs text-slate-400">
                Difficulty
              </p>

              <p className="mt-1 text-sm font-semibold">
                {difficulty}
              </p>
            </div>

            <div>
              <p className="text-xs text-slate-400">
                Type
              </p>

              <p className="mt-1 text-sm font-semibold">
                {interviewType}
              </p>
            </div>

          </div>

        </div>


        {/* CAMERA & MICROPHONE VERIFICATION */}

        <div className="mt-6">
          <CandidateMediaPreview
            stream={stream}
            cameraActive={cameraActive}
            micActive={micActive}
            micLevel={micLevel}
            isChecking={isChecking}
            error={mediaError}
            onRetry={requestAccess}
          />
          <p className="mt-2 text-xs text-slate-500 dark:text-slate-400">
            Both camera and microphone access are required to start. Closing your camera during the session will automatically end the interview.
          </p>
        </div>

        {/* START BUTTON */}

        <div className="mt-6 flex flex-col items-end gap-2">
          {!hasAccess && !isChecking && (
            <p className="text-xs font-medium text-red-600 dark:text-red-400">
              Enable camera and microphone access above to start the interview.
            </p>
          )}

          <button
            type="button"
            onClick={handleStartInterview}
            disabled={!hasAccess || isChecking}
            className="w-full rounded-lg bg-indigo-600 px-6 py-3.5 text-sm font-semibold text-white transition hover:bg-indigo-700 disabled:cursor-not-allowed disabled:opacity-45 sm:w-auto"
          >
            {isChecking ? 'Checking Camera & Mic...' : 'Start Interview →'}
          </button>

        </div>

      </main>
    </SidebarLayout>
  )
}

export default InterviewSetup