import { useEffect, useRef, useState } from 'react'
import { useLocation, useNavigate } from 'react-router-dom'

import SidebarLayout from '../components/SidebarLayout'
import InterviewerAvatar3D from '../components/InterviewerAvatar3D'
import useSpeechSynthesis from '../hooks/useSpeechSynthesis'
import { apiFetch } from '../utils/api'

interface Evaluation {
  score: number
  feedback: string
  strengths: string[]
  improvements: string[]
}

interface InterviewQuestion {
  question: string
  answer: string
  score: number
  feedback: string
  strengths: string[]
  improvements: string[]
}

interface SharedCodeSnippet {
  fileName: string
  language: string
  content: string
  updatedAt: number
}

interface CodeReview {
  score: number
  summary: string
  timeComplexity: string
  spaceComplexity: string
  strengths: string[]
  improvements: string[]
  edgeCases: string[]
}

function Interview() {
  const location = useLocation()
  const navigate = useNavigate()

  const role = location.state?.role || 'tech'
  const roleName = location.state?.roleName || 'Technology'
  const difficulty = location.state?.difficulty || 'Medium'
  const interviewType = location.state?.interviewType || 'Technical'

  const TOTAL_QUESTIONS = 5

  const [question, setQuestion] = useState('')
  const [answer, setAnswer] = useState('')

  const [loading, setLoading] = useState(true)
  const [submitting, setSubmitting] = useState(false)
  const [savingInterview, setSavingInterview] = useState(false)

  const [error, setError] = useState('')
  const [evaluation, setEvaluation] = useState<Evaluation | null>(null)

  const [questionNumber, setQuestionNumber] = useState(1)

  const [isListening, setIsListening] = useState(false)
  const [speechSupported, setSpeechSupported] = useState(true)

  const [completedQuestions, setCompletedQuestions] = useState<InterviewQuestion[]>([])

  const recognitionRef = useRef<SpeechRecognition | null>(null)

  // ---------------------------------------------
  // SPEECH SYNTHESIS (External Voice Configuration)
  // ---------------------------------------------
  const {
    speak,
    stop,
    isSpeaking,
    supported: speechSynthesisSupported,
    voices,
    selectedVoice,
    setSelectedVoice,
    rate,
    setRate,
    isMuted,
    toggleMute,
  } = useSpeechSynthesis()

  const [showVoiceSettings, setShowVoiceSettings] = useState(false)

  // ---------------------------------------------
  // VS CODE INTEGRATION & CODE SHARING STATE
  // ---------------------------------------------
  const [pairingSessionId, setPairingSessionId] = useState<string | null>(null)
  const [pairingCode, setPairingCode] = useState<string | null>(null)
  const [isIdeConnected, setIsIdeConnected] = useState(false)
  const [ideDeviceName, setIdeDeviceName] = useState('')
  const [sharedSnippet, setSharedSnippet] = useState<SharedCodeSnippet | null>(null)
  const [isPairingLoading, setIsPairingLoading] = useState(false)
  const [copiedCode, setCopiedCode] = useState(false)
  const [showIdePanel, setShowIdePanel] = useState(true)

  // Gemini Code Review State
  const [codeReview, setCodeReview] = useState<CodeReview | null>(null)
  const [isReviewingCode, setIsReviewingCode] = useState(false)
  const [codeReviewError, setCodeReviewError] = useState('')

  // ---------------------------------------------
  // PROCTORING & COPY / PASTE DETECTION STATE
  // ---------------------------------------------
  const [isCopyDetected, setIsCopyDetected] = useState(false)
  const [copyAlertMessage, setCopyAlertMessage] = useState('')
  const [copyViolationCount, setCopyViolationCount] = useState(0)
  const copyTimeoutRef = useRef<ReturnType<typeof setTimeout> | null>(null)

  const triggerProctorViolation = (reason: string, spokenWarning: string) => {
    setIsCopyDetected(true)
    setCopyAlertMessage(reason)
    setCopyViolationCount((prev) => prev + 1)

    if (!isMuted) {
      speak(spokenWarning)
    }

    if (copyTimeoutRef.current) clearTimeout(copyTimeoutRef.current)
    copyTimeoutRef.current = setTimeout(() => {
      setIsCopyDetected(false)
      setCopyAlertMessage('')
    }, 6000)
  }

  // Detect tab switching / browser blur during active interview
  useEffect(() => {
    const handleVisibilityChange = () => {
      if (document.hidden && !loading && question) {
        triggerProctorViolation(
          'Window / tab switch detected during active interview.',
          'Notice: Tab switch detected. Please stay focused in the interview room.'
        )
      }
    }

    document.addEventListener('visibilitychange', handleVisibilityChange)
    return () => document.removeEventListener('visibilitychange', handleVisibilityChange)
  }, [loading, question, isMuted])

  // ---------------------------------------------
  // SPEAK CURRENT QUESTION OR EVALUATION
  // ---------------------------------------------
  useEffect(() => {
    if (question && !loading && !isMuted) {
      speak(question)
    }

    return () => {
      stop()
    }
  }, [question, loading, isMuted, speak, stop])

  // ---------------------------------------------
  // GENERATE QUESTION
  // ---------------------------------------------
  const generateQuestion = async () => {
    try {
      setLoading(true)
      setError('')
      setEvaluation(null)
      setCodeReview(null)
      setAnswer('')

      stop()

      const response = await apiFetch('/api/interview/question', {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json',
        },
        body: JSON.stringify({
          role,
          difficulty,
          type: interviewType,
        }),
      })

      const responseText = await response.text()

      if (!response.ok) {
        let errorMessage = 'Unable to generate the interview question.'
        try {
          const errorData = JSON.parse(responseText)
          if (errorData.error) {
            errorMessage = errorData.error
          }
        } catch {
          // not JSON
        }
        throw new Error(errorMessage)
      }

      const data = JSON.parse(responseText)
      setQuestion(data.question)
    } catch (err) {
      console.error('Generate question error:', err)
      setError(err instanceof Error ? err.message : 'Unable to generate the interview question.')
    } finally {
      setLoading(false)
    }
  }

  // ---------------------------------------------
  // INITIAL LOAD
  // ---------------------------------------------
  useEffect(() => {
    generateQuestion()

    const SpeechRecognition = window.SpeechRecognition || window.webkitSpeechRecognition
    if (!SpeechRecognition) {
      setSpeechSupported(false)
    }

    // Auto-initiate VS Code pairing session for the interview
    initiateIdePairing()
  }, [])

  // ---------------------------------------------
  // VS CODE PAIRING & POLLING
  // ---------------------------------------------
  const initiateIdePairing = async () => {
    try {
      setIsPairingLoading(true)

      const response = await apiFetch('/api/interview/ide/pair', {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json',
        },
      })

      if (response.ok) {
        const data = await response.json()
        setPairingSessionId(data.sessionId)
        setPairingCode(data.pairingCode)
      }
    } catch (err) {
      console.warn('IDE pairing initiation failed:', err)
    } finally {
      setIsPairingLoading(false)
    }
  }

  // Polling for VS Code connection and shared code
  useEffect(() => {
    if (!pairingSessionId) return

    const interval = setInterval(async () => {
      try {
        const response = await apiFetch(`/api/interview/ide/poll/${pairingSessionId}`)
        if (response.ok) {
          const data = await response.json()
          setIsIdeConnected(Boolean(data.connected))
          if (data.deviceName) {
            setIdeDeviceName(data.deviceName)
          }
          if (data.latestSnippet && typeof data.latestSnippet === 'object' && data.latestSnippet.content) {
            setSharedSnippet((prev) => {
              if (!prev || prev.updatedAt !== data.latestSnippet.updatedAt) {
                return data.latestSnippet
              }
              return prev
            })
          }
        }
      } catch (err) {
        console.debug('Polling IDE session error:', err)
      }
    }, 2500)

    return () => clearInterval(interval)
  }, [pairingSessionId])

  const copyPairingCode = () => {
    if (pairingCode) {
      navigator.clipboard.writeText(pairingCode)
      setCopiedCode(true)
      setTimeout(() => setCopiedCode(false), 2000)
    }
  }

  // Insert shared code into candidate's answer box
  const handleInsertCodeIntoAnswer = () => {
    if (!sharedSnippet?.content) return
    const formattedSnippet = `\n\`\`\`${sharedSnippet.language || ''}\n${sharedSnippet.content}\n\`\`\`\n`
    setAnswer((prev) => (prev ? `${prev.trim()}\n\n${formattedSnippet}` : formattedSnippet))
  }

  // ---------------------------------------------
  // GEMINI CODE REVIEW
  // ---------------------------------------------
  const handleGeminiCodeReview = async () => {
    const codeToReview = sharedSnippet?.content || answer
    const langToReview = sharedSnippet?.language || 'typescript'

    if (!codeToReview || !codeToReview.trim()) {
      setCodeReviewError('Please share code from VS Code or type your code in the answer box first.')
      return
    }

    try {
      setIsReviewingCode(true)
      setCodeReviewError('')
      setCodeReview(null)

      const response = await apiFetch('/api/interview/ide/review', {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json',
        },
        body: JSON.stringify({
          role,
          question,
          language: langToReview,
          code: codeToReview,
        }),
      })

      if (!response.ok) {
        const errData = await response.json().catch(() => ({}))
        throw new Error(errData.error || 'Failed to review code with Gemini AI.')
      }

      const data = await response.json()
      const parsed: CodeReview =
        typeof data.review === 'string' ? JSON.parse(data.review) : data.review

      setCodeReview(parsed)

      // Optionally speak a brief summary using 3D avatar voice
      if (parsed.summary && !isMuted) {
        speak(`Gemini Code Review: ${parsed.summary}`)
      }
    } catch (err) {
      console.error('Gemini code review error:', err)
      setCodeReviewError(err instanceof Error ? err.message : 'Unable to review code.')
    } finally {
      setIsReviewingCode(false)
    }
  }

  // ---------------------------------------------
  // VOICE INPUT (STT)
  // ---------------------------------------------
  const startListening = () => {
    const SpeechRecognition = window.SpeechRecognition || window.webkitSpeechRecognition

    if (!SpeechRecognition) {
      setError('Voice input is not supported. Please use Google Chrome.')
      return
    }

    try {
      const recognition = new SpeechRecognition()
      recognition.continuous = true
      recognition.interimResults = true
      recognition.lang = 'en-US'

      recognition.onstart = () => {
        setIsListening(true)
        setError('')
      }

      recognition.onresult = (event) => {
        let finalTranscript = ''
        for (let i = event.resultIndex; i < event.results.length; i++) {
          const transcript = event.results[i][0].transcript
          if (event.results[i].isFinal) {
            finalTranscript += transcript + ' '
          }
        }

        if (finalTranscript.trim()) {
          setAnswer((previous) => {
            const separator = previous.trim() ? ' ' : ''
            return previous + separator + finalTranscript.trim()
          })
        }
      }

      recognition.onerror = (event) => {
        console.error('Speech recognition error:', event.error)
        setIsListening(false)

        if (event.error === 'not-allowed') {
          setError('Microphone permission was blocked. Allow microphone access in Chrome.')
        } else if (event.error === 'no-speech') {
          setError('No speech detected. Please try speaking again.')
        } else {
          setError('Voice input stopped. Please try again.')
        }
      }

      recognition.onend = () => {
        setIsListening(false)
      }

      recognitionRef.current = recognition
      recognition.start()
    } catch (err) {
      console.error(err)
      setIsListening(false)
      setError('Unable to start the microphone. Check browser permissions.')
    }
  }

  const stopListening = () => {
    if (recognitionRef.current) {
      recognitionRef.current.stop()
      recognitionRef.current = null
    }
    setIsListening(false)
  }

  // ---------------------------------------------
  // SUBMIT ANSWER
  // ---------------------------------------------
  const handleSubmitAnswer = async () => {
    if (!answer.trim()) {
      setError('Please write or speak an answer before submitting.')
      return
    }

    if (isListening) {
      stopListening()
    }

    stop()

    try {
      setSubmitting(true)
      setError('')

      const response = await apiFetch('/api/interview/evaluate', {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json',
        },
        body: JSON.stringify({
          role,
          question,
          answer,
        }),
      })

      if (!response.ok) {
        const errorData = await response.json().catch(() => ({}))
        throw new Error(errorData.error || 'Failed to evaluate answer')
      }

      const data = await response.json()
      const parsedEvaluation: Evaluation =
        typeof data.evaluation === 'string' ? JSON.parse(data.evaluation) : data.evaluation

      setEvaluation(parsedEvaluation)

      // 3D Avatar speaks the evaluation summary
      if (parsedEvaluation.feedback && !isMuted) {
        speak(`Score: ${parsedEvaluation.score} out of 10. ${parsedEvaluation.feedback}`)
      }

      const completedQuestion: InterviewQuestion = {
        question,
        answer,
        score: parsedEvaluation.score,
        feedback: parsedEvaluation.feedback,
        strengths: parsedEvaluation.strengths || [],
        improvements: parsedEvaluation.improvements || [],
      }

      setCompletedQuestions((previous) => [
        ...previous.filter((item) => item.question !== question),
        completedQuestion,
      ])
    } catch (err) {
      console.error(err)
      setError(err instanceof Error ? err.message : 'Unable to evaluate your answer. Please try again.')
    } finally {
      setSubmitting(false)
    }
  }

  // ---------------------------------------------
  // SAVE INTERVIEW
  // ---------------------------------------------
  const saveInterview = async (questionsToSave: InterviewQuestion[]) => {
    try {
      setSavingInterview(true)
      setError('')

      const savedUser = localStorage.getItem('user')
      if (!savedUser) return false

      const user = JSON.parse(savedUser)
      const totalScore = questionsToSave.reduce((sum, item) => sum + item.score, 0)
      const overallScore = questionsToSave.length > 0 ? totalScore / questionsToSave.length : 0

      const response = await apiFetch('/api/interviews', {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json',
        },
        body: JSON.stringify({
          userEmail: user.email,
          role,
          difficulty,
          interviewType,
          questions: questionsToSave,
          overallScore: Number(overallScore.toFixed(1)),
        }),
      })

      if (!response.ok) {
        throw new Error('Failed to save interview')
      }

      return true
    } catch (err) {
      console.error(err)
      setError('Your interview could not be saved.')
      return false
    } finally {
      setSavingInterview(false)
    }
  }

  // ---------------------------------------------
  // NEXT QUESTION
  // ---------------------------------------------
  const handleNextQuestion = async () => {
    if (!evaluation) {
      setError('Please submit your answer first.')
      return
    }

    if (questionNumber >= TOTAL_QUESTIONS) {
      return
    }

    if (isListening) {
      stopListening()
    }

    stop()
    setQuestionNumber((previous) => previous + 1)
    await generateQuestion()
  }

  // ---------------------------------------------
  // FINISH
  // ---------------------------------------------
  const handleFinishInterview = async () => {
    if (!evaluation) {
      setError('Please submit your answer before finishing.')
      return
    }

    if (isListening) {
      stopListening()
    }

    stop()

    const finalQuestion: InterviewQuestion = {
      question,
      answer,
      score: evaluation.score,
      feedback: evaluation.feedback,
      strengths: evaluation.strengths || [],
      improvements: evaluation.improvements || [],
    }

    const finalQuestions = [
      ...completedQuestions.filter((item) => item.question !== question),
      finalQuestion,
    ]

    const saved = await saveInterview(finalQuestions)
    if (saved) {
      navigate('/dashboard')
    }
  }

  // ---------------------------------------------
  // EXIT
  // ---------------------------------------------
  const handleExitInterview = () => {
    if (isListening) {
      stopListening()
    }
    stop()
    navigate('/dashboard')
  }

  const progress = (questionNumber / TOTAL_QUESTIONS) * 100

  return (
    <SidebarLayout>
      <main className="mx-auto max-w-7xl px-4 py-6 sm:px-6 lg:px-8">
        {/* TOP HEADER */}
        <div className="mb-6 flex flex-col gap-4 lg:flex-row lg:items-center lg:justify-between">
          <div className="flex items-center gap-4">
            <button
              type="button"
              onClick={handleExitInterview}
              className="flex h-11 w-11 items-center justify-center rounded-xl border border-slate-200 bg-white text-xl shadow-sm transition hover:bg-slate-50 dark:border-slate-800 dark:bg-slate-900"
            >
              ←
            </button>

            <div>
              <p className="text-xs font-semibold uppercase tracking-[0.18em] text-blue-600">
                AI Interview Session
              </p>
              <h1 className="mt-1 text-2xl font-bold sm:text-3xl">{roleName}</h1>
              <p className="mt-1 text-sm text-slate-500 dark:text-slate-400">
                {difficulty} · {interviewType} · 3D Avatar Active · External Voice
              </p>
            </div>
          </div>

          <div className="flex items-center gap-3">
            <button
              type="button"
              onClick={() => setShowVoiceSettings((prev) => !prev)}
              className="flex items-center gap-2 rounded-xl border border-slate-200 bg-white px-3.5 py-2.5 text-xs font-semibold text-slate-700 shadow-sm transition hover:bg-slate-50 dark:border-slate-800 dark:bg-slate-900 dark:text-slate-300"
            >
              <span>⚙️</span>
              <span>Voice Settings</span>
            </button>

            <button
              type="button"
              onClick={() => setShowIdePanel((prev) => !prev)}
              className={`flex items-center gap-2 rounded-xl border px-3.5 py-2.5 text-xs font-semibold shadow-sm transition ${
                isIdeConnected
                  ? 'border-emerald-300 bg-emerald-50 text-emerald-700 dark:border-emerald-800 dark:bg-emerald-950/40 dark:text-emerald-300'
                  : 'border-slate-200 bg-white text-slate-700 hover:bg-slate-50 dark:border-slate-800 dark:bg-slate-900 dark:text-slate-300'
              }`}
            >
              <span className={`h-2 w-2 rounded-full ${isIdeConnected ? 'bg-emerald-500 animate-pulse' : 'bg-slate-400'}`} />
              <span>VS Code {isIdeConnected ? 'Connected' : 'Extension'}</span>
            </button>

            <div className="rounded-xl border border-slate-200 bg-white px-4 py-2.5 text-sm font-semibold shadow-sm dark:border-slate-800 dark:bg-slate-900">
              Question {questionNumber} / {TOTAL_QUESTIONS}
            </div>

            <button
              type="button"
              onClick={handleExitInterview}
              className="rounded-xl border border-slate-200 bg-white px-4 py-2.5 text-sm font-semibold text-slate-600 shadow-sm transition hover:bg-slate-50 dark:border-slate-800 dark:bg-slate-900 dark:text-slate-300"
            >
              Exit
            </button>
          </div>
        </div>

        {/* VOICE SETTINGS MODAL / DRAWER */}
        {showVoiceSettings && (
          <div className="mb-6 rounded-2xl border border-blue-200 bg-blue-50/50 p-5 shadow-sm dark:border-blue-900 dark:bg-blue-950/20">
            <div className="flex items-center justify-between">
              <h3 className="text-sm font-bold text-slate-900 dark:text-white flex items-center gap-2">
                <span>🔊</span> External Voice Configuration
              </h3>
              <button
                type="button"
                onClick={() => setShowVoiceSettings(false)}
                className="text-xs text-slate-400 hover:text-slate-600 dark:hover:text-slate-200"
              >
                ✕ Close
              </button>
            </div>

            <div className="mt-4 grid gap-4 sm:grid-cols-3">
              {/* Voice select */}
              <div>
                <label className="block text-xs font-semibold text-slate-600 dark:text-slate-300 mb-1">
                  Browser Voice
                </label>
                <select
                  value={selectedVoice?.name || ''}
                  onChange={(e) => {
                    const chosen = voices.find((v) => v.name === e.target.value)
                    if (chosen) setSelectedVoice(chosen.voice)
                  }}
                  className="w-full rounded-xl border border-slate-200 bg-white p-2.5 text-xs text-slate-700 dark:border-slate-700 dark:bg-slate-900 dark:text-slate-200"
                >
                  {voices.map((v) => (
                    <option key={v.name} value={v.name}>
                      {v.name} ({v.lang})
                    </option>
                  ))}
                </select>
              </div>

              {/* Speed / Rate */}
              <div>
                <div className="flex justify-between text-xs font-semibold text-slate-600 dark:text-slate-300 mb-1">
                  <span>Speech Speed</span>
                  <span>{rate.toFixed(1)}x</span>
                </div>
                <input
                  type="range"
                  min="0.7"
                  max="1.5"
                  step="0.1"
                  value={rate}
                  onChange={(e) => setRate(parseFloat(e.target.value))}
                  className="w-full accent-blue-600"
                />
              </div>

              {/* Mute and Test */}
              <div className="flex items-end gap-2">
                <button
                  type="button"
                  onClick={toggleMute}
                  className={`flex-1 rounded-xl px-4 py-2.5 text-xs font-semibold transition ${
                    isMuted
                      ? 'bg-amber-100 text-amber-800 dark:bg-amber-950 dark:text-amber-200'
                      : 'bg-slate-100 text-slate-700 dark:bg-slate-800 dark:text-slate-200'
                  }`}
                >
                  {isMuted ? '🔇 Unmute Avatar' : '🔊 Mute Avatar'}
                </button>
                <button
                  type="button"
                  onClick={() => speak('Hello! I am your KestrelPrep 3D AI technical interviewer.')}
                  className="rounded-xl bg-blue-600 px-4 py-2.5 text-xs font-semibold text-white transition hover:bg-blue-700"
                >
                  Test Voice
                </button>
              </div>
            </div>
          </div>
        )}

        {/* PROGRESS BAR */}
        <div className="mb-6 rounded-2xl border border-slate-200 bg-white p-4 shadow-sm dark:border-slate-800 dark:bg-slate-900">
          <div className="mb-2 flex justify-between text-xs font-medium text-slate-500 dark:text-slate-400">
            <span>Interview progress</span>
            <span>{Math.round(progress)}%</span>
          </div>

          <div className="h-2 overflow-hidden rounded-full bg-slate-100 dark:bg-slate-800">
            <div
              className="h-full rounded-full bg-linear-to-r from-blue-500 to-violet-500 transition-all duration-500"
              style={{ width: `${progress}%` }}
            />
          </div>
        </div>

        {/* ERROR */}
        {error && (
          <div className="mb-6 rounded-xl border border-red-200 bg-red-50 px-4 py-3 text-sm text-red-700 dark:border-red-900 dark:bg-red-950/40 dark:text-red-300">
            {error}
          </div>
        )}

        {/* MAIN GRID */}
        <div className="grid gap-6 lg:grid-cols-[minmax(0,1fr)_380px]">
          {/* LEFT SIDE: QUESTION & CODE/ANSWER & EVALUATION */}
          <div className="space-y-6">
            {/* QUESTION CARD */}
            <section
              onCopy={() => {
                triggerProctorViolation(
                  'Question copy attempt flagged by AI proctor.',
                  'Notice: Copying the interview question is tracked by the AI proctor.'
                )
              }}
              className="overflow-hidden rounded-3xl border border-slate-200 bg-white shadow-sm dark:border-slate-800 dark:bg-slate-900"
            >
              <div className="border-b border-slate-100 px-6 py-5 dark:border-slate-800 sm:px-8">
                <div className="flex items-center justify-between">
                  <div>
                    <p className="text-xs font-bold uppercase tracking-[0.16em] text-blue-600">
                      Current question
                    </p>
                    <p className="mt-1 text-xs text-slate-400">Question {questionNumber}</p>
                  </div>

                  {speechSynthesisSupported && (
                    <button
                      type="button"
                      onClick={() => (isSpeaking ? stop() : speak(question))}
                      disabled={!question}
                      className="flex items-center gap-2 rounded-xl border border-slate-200 bg-slate-50 px-4 py-2.5 text-sm font-semibold transition hover:bg-slate-100 disabled:opacity-50 dark:border-slate-700 dark:bg-slate-800 dark:hover:bg-slate-700"
                    >
                      <span>{isSpeaking ? '■' : '🔊'}</span>
                      <span>{isSpeaking ? 'Stop Avatar' : 'Avatar Speak'}</span>
                    </button>
                  )}
                </div>
              </div>

              <div className="p-6 sm:p-8">
                {loading ? (
                  <div className="flex min-h-45 items-center justify-center">
                    <div className="text-center">
                      <div className="mx-auto mb-4 h-9 w-9 animate-spin rounded-full border-4 border-slate-200 border-t-blue-600" />
                      <p className="text-sm font-medium text-slate-600 dark:text-slate-300">
                        AI interviewer is generating your question...
                      </p>
                    </div>
                  </div>
                ) : (
                  <div className="min-h-45">
                    <h2 className="max-w-4xl text-2xl font-semibold leading-relaxed tracking-tight sm:text-3xl">
                      {question}
                    </h2>

                    <div className="mt-6 flex flex-wrap gap-2">
                      <span className="rounded-full bg-blue-50 px-3 py-1 text-xs font-semibold text-blue-700 dark:bg-blue-950/40 dark:text-blue-300">
                        {roleName}
                      </span>
                      <span className="rounded-full bg-violet-50 px-3 py-1 text-xs font-semibold text-violet-700 dark:bg-violet-950/40 dark:text-violet-300">
                        {difficulty}
                      </span>
                      <span className="rounded-full bg-slate-100 px-3 py-1 text-xs font-semibold text-slate-600 dark:bg-slate-800 dark:text-slate-300">
                        {interviewType}
                      </span>
                    </div>
                  </div>
                )}
              </div>
            </section>

            {/* VS CODE EXTENSION CODE SHARING DRAWER */}
            {showIdePanel && (
              <section className="rounded-3xl border border-slate-200 bg-white p-6 shadow-sm dark:border-slate-800 dark:bg-slate-900">
                <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3 border-b border-slate-100 pb-4 dark:border-slate-800">
                  <div className="flex items-center gap-2.5">
                    <div className="flex h-9 w-9 items-center justify-center rounded-xl bg-blue-500/10 text-blue-600 font-mono text-sm font-bold">
                      {'{ }'}
                    </div>
                    <div>
                      <h3 className="text-sm font-bold text-slate-900 dark:text-white flex items-center gap-2">
                        <span>VS Code Integration</span>
                        <span
                          className={`rounded-full px-2 py-0.5 text-[10px] font-semibold ${
                            isIdeConnected
                              ? 'bg-emerald-100 text-emerald-700 dark:bg-emerald-950/60 dark:text-emerald-300'
                              : 'bg-slate-100 text-slate-600 dark:bg-slate-800 dark:text-slate-300'
                          }`}
                        >
                          {isIdeConnected ? `Connected: ${ideDeviceName || 'VS Code'}` : 'Extension Pairing'}
                        </span>
                      </h3>
                      <p className="text-xs text-slate-400">
                        Share live code from VS Code to your interview session
                      </p>
                    </div>
                  </div>

                  {/* Pairing Code & Launch HUD */}
                  <div className="flex flex-wrap items-center gap-2">
                    {pairingCode ? (
                      <>
                        <a
                          href={`vscode://kestrelprep.kestrelprep-ide/connect?code=${pairingCode}`}
                          className="flex items-center gap-1.5 rounded-xl bg-blue-600 px-3 py-1.5 text-xs font-semibold text-white shadow-sm transition hover:bg-blue-700 active:scale-95"
                          title="Click to automatically open VS Code and connect to this interview session"
                        >
                          <span>🚀</span>
                          <span>Open & Connect in VS Code</span>
                        </a>

                        <div className="flex items-center gap-1.5 rounded-xl border border-dashed border-indigo-300 bg-indigo-50/60 px-3 py-1.5 dark:border-indigo-800 dark:bg-indigo-950/30">
                          <span className="text-[11px] text-indigo-500 uppercase font-semibold">Code:</span>
                          <span className="font-mono text-xs font-bold tracking-wider text-indigo-700 dark:text-indigo-300">
                            {pairingCode}
                          </span>
                          <button
                            type="button"
                            onClick={copyPairingCode}
                            className="ml-1 rounded px-1.5 py-0.5 text-[10px] font-semibold bg-indigo-200/60 text-indigo-800 hover:bg-indigo-200 dark:bg-indigo-900 dark:text-indigo-200"
                          >
                            {copiedCode ? '✓ Copied' : 'Copy'}
                          </button>
                        </div>
                      </>
                    ) : (
                      <button
                        type="button"
                        onClick={initiateIdePairing}
                        disabled={isPairingLoading}
                        className="rounded-xl border border-slate-200 px-3 py-1.5 text-xs font-semibold text-slate-600 hover:bg-slate-50 dark:border-slate-700 dark:text-slate-300"
                      >
                        {isPairingLoading ? 'Pairing...' : 'Generate Code'}
                      </button>
                    )}
                  </div>
                </div>

                {/* Shared Code View or Empty State */}
                {sharedSnippet ? (
                  <div className="mt-4 space-y-3">
                    <div className="flex items-center justify-between text-xs">
                      <div className="flex items-center gap-2">
                        <span className="font-mono font-semibold text-blue-600 dark:text-blue-400">
                          📄 {sharedSnippet.fileName}
                        </span>
                        <span className="rounded bg-slate-100 px-2 py-0.5 font-mono text-[10px] text-slate-500 dark:bg-slate-800">
                          {sharedSnippet.language}
                        </span>
                      </div>

                      <div className="flex items-center gap-2">
                        <button
                          type="button"
                          onClick={handleInsertCodeIntoAnswer}
                          className="rounded-lg border border-slate-200 bg-white px-2.5 py-1 text-xs font-medium text-slate-700 transition hover:bg-slate-50 dark:border-slate-700 dark:bg-slate-800 dark:text-slate-200"
                        >
                          + Insert into Answer
                        </button>
                        <button
                          type="button"
                          onClick={handleGeminiCodeReview}
                          disabled={isReviewingCode}
                          className="flex items-center gap-1.5 rounded-lg bg-linear-to-r from-blue-600 to-indigo-600 px-3 py-1 text-xs font-semibold text-white shadow-sm transition hover:from-blue-700 hover:to-indigo-700 disabled:opacity-50"
                        >
                          <span>✨</span>
                          <span>{isReviewingCode ? 'Reviewing...' : 'Review with Gemini AI'}</span>
                        </button>
                      </div>
                    </div>

                    {/* Code Container */}
                    <pre className="max-h-60 overflow-auto rounded-2xl border border-slate-800 bg-slate-950 p-4 font-mono text-xs text-slate-200 leading-relaxed">
                      <code>{sharedSnippet.content}</code>
                    </pre>
                  </div>
                ) : (
                  <div className="mt-4 rounded-2xl border border-dashed border-slate-200 bg-slate-50/70 p-4 text-center dark:border-slate-800 dark:bg-slate-950/50">
                    <p className="text-xs text-slate-600 dark:text-slate-400">
                      Click <strong className="text-blue-600 dark:text-blue-400">Open & Connect in VS Code</strong> above to launch and connect automatically, or open VS Code and press <kbd className="rounded bg-slate-200 px-1 py-0.5 dark:bg-slate-800 font-mono text-[11px]">Ctrl+Shift+P</kbd> &rarr; <code className="rounded bg-slate-200 px-1 py-0.5 dark:bg-slate-800 font-mono text-[11px]">KestrelPrep: Connect to Interview Session</code> with code{' '}
                      <strong className="text-blue-600 dark:text-blue-400 font-mono">{pairingCode || '...'}</strong>. Then right-click any code file to share!
                    </p>
                  </div>
                )}

                {/* Gemini Code Review Error */}
                {codeReviewError && (
                  <div className="mt-3 rounded-xl border border-red-200 bg-red-50 p-3 text-xs text-red-700 dark:border-red-900 dark:bg-red-950/40 dark:text-red-300">
                    {codeReviewError}
                  </div>
                )}

                {/* Gemini Code Review Results Card */}
                {codeReview && (
                  <div className="mt-4 rounded-2xl border border-indigo-200 bg-linear-to-b from-indigo-50/60 to-white p-5 dark:border-indigo-900/60 dark:from-indigo-950/30 dark:to-slate-900">
                    <div className="flex items-start justify-between gap-4">
                      <div>
                        <div className="flex items-center gap-2">
                          <span className="text-sm">✨</span>
                          <h4 className="text-sm font-bold text-slate-900 dark:text-white">
                            Gemini Code Review
                          </h4>
                          <span className="rounded-full bg-indigo-100 px-2.5 py-0.5 text-xs font-bold text-indigo-700 dark:bg-indigo-900 dark:text-indigo-300">
                            Score: {codeReview.score}/10
                          </span>
                        </div>
                        <p className="mt-1 text-xs text-slate-600 dark:text-slate-300">
                          {codeReview.summary}
                        </p>
                      </div>

                      {/* Complexity Badges */}
                      <div className="flex flex-col gap-1 text-right shrink-0">
                        <span className="rounded-lg bg-blue-50 px-2.5 py-1 font-mono text-[11px] font-semibold text-blue-700 dark:bg-blue-950 dark:text-blue-300">
                          Time: {codeReview.timeComplexity}
                        </span>
                        <span className="rounded-lg bg-violet-50 px-2.5 py-1 font-mono text-[11px] font-semibold text-violet-700 dark:bg-violet-950 dark:text-violet-300">
                          Space: {codeReview.spaceComplexity}
                        </span>
                      </div>
                    </div>

                    <div className="mt-4 grid gap-3 md:grid-cols-2">
                      {codeReview.strengths && codeReview.strengths.length > 0 && (
                        <div className="rounded-xl border border-emerald-100 bg-emerald-50/40 p-3 dark:border-emerald-900/40 dark:bg-emerald-950/20">
                          <p className="text-[11px] font-bold text-emerald-700 dark:text-emerald-400 uppercase tracking-wider">
                            Strengths
                          </p>
                          <ul className="mt-1.5 space-y-1 text-xs text-slate-700 dark:text-slate-300">
                            {codeReview.strengths.map((s, i) => (
                              <li key={i} className="flex items-start gap-1.5">
                                <span className="text-emerald-600">✓</span>
                                <span>{s}</span>
                              </li>
                            ))}
                          </ul>
                        </div>
                      )}

                      {codeReview.improvements && codeReview.improvements.length > 0 && (
                        <div className="rounded-xl border border-amber-100 bg-amber-50/40 p-3 dark:border-amber-900/40 dark:bg-amber-950/20">
                          <p className="text-[11px] font-bold text-amber-700 dark:text-amber-400 uppercase tracking-wider">
                            Recommendations
                          </p>
                          <ul className="mt-1.5 space-y-1 text-xs text-slate-700 dark:text-slate-300">
                            {codeReview.improvements.map((imp, i) => (
                              <li key={i} className="flex items-start gap-1.5">
                                <span className="text-amber-600">→</span>
                                <span>{imp}</span>
                              </li>
                            ))}
                          </ul>
                        </div>
                      )}
                    </div>
                  </div>
                )}
              </section>
            )}

            {/* ANSWER SECTION */}
            {!loading && (
              <section className="rounded-3xl border border-slate-200 bg-white p-6 shadow-sm dark:border-slate-800 dark:bg-slate-900 sm:p-8">
                <div className="mb-4 flex items-center justify-between">
                  <div>
                    <h2 className="font-semibold">Your answer</h2>
                    <p className="mt-1 text-xs text-slate-400">
                      Type your answer, use voice dictation, or share code from VS Code.
                    </p>
                  </div>

                  <span className="text-xs text-slate-400">{answer.length} chars</span>
                </div>

                {/* Proctor Violation Notice Banner */}
                {isCopyDetected && (
                  <div className="mb-4 flex items-center gap-2 rounded-xl border border-red-500/50 bg-red-50 p-3 text-xs text-red-700 dark:border-red-900/60 dark:bg-red-950/40 dark:text-red-300 animate-pulse">
                    <span className="text-base">🚨</span>
                    <div>
                      <p className="font-bold">AI Proctor Alert: External Copy / Paste Detected</p>
                      <p className="text-[11px] text-red-600 dark:text-red-400">
                        {copyAlertMessage || 'Please formulate your response independently in your own words.'}
                      </p>
                    </div>
                  </div>
                )}

                <textarea
                  id="answer"
                  value={answer}
                  onChange={(event) => setAnswer(event.target.value)}
                  onPaste={(event) => {
                    const pasted = event.clipboardData.getData('text')
                    if (pasted && pasted.trim().length > 10) {
                      triggerProctorViolation(
                        'Clipboard paste detected in answer area. Please type answers in your own words.',
                        'Warning: External paste detected. Please articulate your answer in your own words.'
                      )
                    }
                  }}
                  disabled={!!evaluation || submitting}
                  placeholder="Start typing your answer or explanation here..."
                  rows={8}
                  className={`w-full resize-none rounded-2xl border p-5 font-mono text-sm leading-7 outline-none transition focus:ring-4 disabled:cursor-not-allowed disabled:opacity-70 dark:bg-slate-950 dark:focus:bg-slate-950 ${
                    isCopyDetected
                      ? 'border-red-500 bg-red-50/20 focus:border-red-600 focus:ring-red-500/20'
                      : 'border-slate-200 bg-slate-50 focus:border-blue-500 focus:bg-white focus:ring-blue-500/10 dark:border-slate-700'
                  }`}
                />

                <div className="mt-4 flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
                  <div className="flex flex-wrap gap-2">
                    {speechSupported && !evaluation && (
                      !isListening ? (
                        <button
                          type="button"
                          onClick={startListening}
                          disabled={submitting}
                          className="flex items-center gap-2 rounded-xl border border-slate-200 bg-white px-4 py-2.5 text-sm font-semibold shadow-sm transition hover:bg-slate-50 disabled:opacity-50 dark:border-slate-700 dark:bg-slate-900 dark:hover:bg-slate-800"
                        >
                          🎤 Start speaking
                        </button>
                      ) : (
                        <button
                          type="button"
                          onClick={stopListening}
                          className="flex items-center gap-2 rounded-xl bg-red-50 px-4 py-2.5 text-sm font-semibold text-red-700 dark:bg-red-950/40 dark:text-red-300"
                        >
                          <span className="h-2 w-2 animate-pulse rounded-full bg-red-500" />
                          Stop speaking
                        </button>
                      )
                    )}

                    {isListening && (
                      <span className="flex items-center rounded-xl bg-slate-100 px-4 py-2.5 text-xs text-slate-500 dark:bg-slate-800 dark:text-slate-300">
                        Listening to candidate voice...
                      </span>
                    )}
                  </div>

                  {!evaluation && (
                    <button
                      type="button"
                      onClick={handleSubmitAnswer}
                      disabled={!answer.trim() || submitting}
                      className="rounded-xl bg-slate-950 px-6 py-3 text-sm font-semibold text-white transition hover:bg-slate-800 disabled:cursor-not-allowed disabled:opacity-40 dark:bg-white dark:text-slate-950 dark:hover:bg-slate-200"
                    >
                      {submitting ? 'Avatar evaluating...' : 'Submit answer →'}
                    </button>
                  )}
                </div>
              </section>
            )}

            {/* EVALUATION REPORT */}
            {evaluation && (
              <section className="rounded-3xl border border-slate-200 bg-white p-6 shadow-sm dark:border-slate-800 dark:bg-slate-900 sm:p-8">
                <div className="flex flex-col gap-6 sm:flex-row sm:items-start sm:justify-between">
                  <div>
                    <p className="text-xs font-bold uppercase tracking-[0.16em] text-blue-600">
                      AI Interviewer Evaluation
                    </p>
                    <h2 className="mt-1 text-2xl font-bold">Performance Feedback</h2>
                  </div>

                  <div className="flex h-24 w-24 shrink-0 flex-col items-center justify-center rounded-full border-8 border-blue-100 bg-blue-50 dark:border-blue-950 dark:bg-blue-950/40">
                    <span className="text-2xl font-bold text-blue-600">{evaluation.score}</span>
                    <span className="text-xs text-slate-400">/ 10</span>
                  </div>
                </div>

                <div className="mt-6 rounded-2xl bg-slate-50 p-5 dark:bg-slate-950">
                  <h3 className="font-semibold">Interviewer Feedback</h3>
                  <p className="mt-2 text-sm leading-7 text-slate-600 dark:text-slate-300">
                    {evaluation.feedback}
                  </p>
                </div>

                <div className="mt-6 grid gap-4 md:grid-cols-2">
                  <div className="rounded-2xl border border-emerald-100 bg-emerald-50/60 p-5 dark:border-emerald-900 dark:bg-emerald-950/20">
                    <h3 className="font-semibold text-emerald-700 dark:text-emerald-300">
                      Strengths
                    </h3>
                    <div className="mt-3 space-y-2">
                      {evaluation.strengths.map((item, index) => (
                        <div
                          key={index}
                          className="rounded-xl bg-white px-4 py-3 text-sm dark:bg-slate-900"
                        >
                          ✓ {item}
                        </div>
                      ))}
                    </div>
                  </div>

                  <div className="rounded-2xl border border-amber-100 bg-amber-50/60 p-5 dark:border-amber-900 dark:bg-amber-950/20">
                    <h3 className="font-semibold text-amber-700 dark:text-amber-300">
                      Areas to improve
                    </h3>
                    <div className="mt-3 space-y-2">
                      {evaluation.improvements.map((item, index) => (
                        <div
                          key={index}
                          className="rounded-xl bg-white px-4 py-3 text-sm dark:bg-slate-900"
                        >
                          → {item}
                        </div>
                      ))}
                    </div>
                  </div>
                </div>

                <div className="mt-8 flex justify-end">
                  {questionNumber < TOTAL_QUESTIONS ? (
                    <button
                      type="button"
                      onClick={handleNextQuestion}
                      disabled={loading}
                      className="rounded-xl bg-blue-600 px-6 py-3 text-sm font-semibold text-white transition hover:bg-blue-700 disabled:opacity-50"
                    >
                      {loading ? 'Preparing...' : 'Next question →'}
                    </button>
                  ) : (
                    <button
                      type="button"
                      onClick={handleFinishInterview}
                      disabled={savingInterview}
                      className="rounded-xl bg-blue-600 px-6 py-3 text-sm font-semibold text-white transition hover:bg-blue-700 disabled:opacity-50"
                    >
                      {savingInterview ? 'Saving...' : 'Finish interview →'}
                    </button>
                  )}
                </div>
              </section>
            )}
          </div>

          {/* RIGHT SIDE: 3D AVATAR & QUESTION LIST */}
          <aside className="space-y-6 lg:sticky lg:top-6">
            {/* 3D AVATAR COMPONENT */}
            <InterviewerAvatar3D
              isSpeaking={isSpeaking}
              isListening={isListening}
              isLoading={loading || submitting || isReviewingCode}
              isCopyDetected={isCopyDetected}
              copyAlertMessage={copyAlertMessage}
              interviewerName="Kestrel AI (Aria)"
              interviewerRole={`${roleName} Interviewer`}
              isMuted={isMuted}
              onToggleMute={toggleMute}
            />

            {/* PROCTORING INTEGRITY HUD BADGE */}
            {copyViolationCount > 0 && (
              <div className="rounded-2xl border border-red-500/40 bg-red-50 p-4 text-xs dark:border-red-900/60 dark:bg-red-950/40">
                <div className="flex items-center justify-between font-semibold text-red-800 dark:text-red-200">
                  <span className="flex items-center gap-1.5">
                    <span>🛡️</span>
                    <span>AI Proctor Alerts</span>
                  </span>
                  <span className="rounded-full bg-red-200 px-2 py-0.5 text-[10px] text-red-900 dark:bg-red-900 dark:text-red-100">
                    {copyViolationCount} Flag{copyViolationCount > 1 ? 's' : ''}
                  </span>
                </div>
                <p className="mt-1 text-slate-600 dark:text-slate-400 text-[11px]">
                  Clipboard copy/paste or window shifts are logged by your AI interviewer.
                </p>
              </div>
            )}

            {/* QUESTION LIST & SESSION DETAILS */}
            <div className="rounded-3xl border border-slate-200 bg-white p-5 shadow-sm dark:border-slate-800 dark:bg-slate-900">
              <div className="flex items-center justify-between">
                <div>
                  <h2 className="font-bold">Question list</h2>
                  <p className="mt-1 text-xs text-slate-400">Interview progress</p>
                </div>

                <div className="rounded-lg bg-blue-50 px-3 py-1.5 text-xs font-bold text-blue-600 dark:bg-blue-950/40 dark:text-blue-300">
                  {questionNumber}/{TOTAL_QUESTIONS}
                </div>
              </div>

              <div className="mt-5 space-y-3">
                {Array.from({ length: TOTAL_QUESTIONS }, (_, index) => {
                  const number = index + 1
                  const completed = completedQuestions[number - 1]
                  const current = number === questionNumber

                  return (
                    <div
                      key={number}
                      className={`rounded-2xl border p-4 transition ${
                        current
                          ? 'border-blue-300 bg-blue-50/60 dark:border-blue-800 dark:bg-blue-950/20'
                          : completed
                          ? 'border-emerald-200 bg-emerald-50/40 dark:border-emerald-900 dark:bg-emerald-950/20'
                          : 'border-slate-200 dark:border-slate-800'
                      }`}
                    >
                      <div className="flex items-start gap-3">
                        <div
                          className={`flex h-8 w-8 shrink-0 items-center justify-center rounded-lg text-xs font-bold ${
                            completed
                              ? 'bg-emerald-100 text-emerald-700 dark:bg-emerald-900 dark:text-emerald-300'
                              : current
                              ? 'bg-blue-600 text-white'
                              : 'bg-slate-100 text-slate-500 dark:bg-slate-800'
                          }`}
                        >
                          {completed ? '✓' : String(number).padStart(2, '0')}
                        </div>

                        <div className="min-w-0">
                          <p className="text-sm font-semibold">Question {number}</p>
                          <p className="mt-1 text-xs leading-5 text-slate-400">
                            {completed
                              ? `${completed.score}/10 completed`
                              : current
                              ? 'Answer this question'
                              : 'Not started'}
                          </p>
                        </div>
                      </div>
                    </div>
                  )
                })}
              </div>

              <div className="mt-5 rounded-2xl bg-slate-50 p-4 dark:bg-slate-950">
                <p className="text-xs font-semibold text-slate-500">Configuration</p>
                <div className="mt-3 space-y-2 text-xs">
                  <div className="flex justify-between">
                    <span className="text-slate-400">Avatar Style</span>
                    <span className="font-semibold text-blue-600 dark:text-blue-400">3D Hologram</span>
                  </div>
                  <div className="flex justify-between">
                    <span className="text-slate-400">Voice Engine</span>
                    <span className="font-semibold text-slate-700 dark:text-slate-300">External ({selectedVoice?.name ? selectedVoice.name.substring(0, 16) + '...' : 'System Natural'})</span>
                  </div>
                  <div className="flex justify-between">
                    <span className="text-slate-400">VS Code Sync</span>
                    <span className="font-semibold text-emerald-600 dark:text-emerald-400">
                      {isIdeConnected ? 'Active' : 'Ready to pair'}
                    </span>
                  </div>
                  <div className="flex justify-between">
                    <span className="text-slate-400">Difficulty</span>
                    <span className="font-semibold">{difficulty}</span>
                  </div>
                  <div className="flex justify-between">
                    <span className="text-slate-400">Interview Type</span>
                    <span className="font-semibold">{interviewType}</span>
                  </div>
                </div>
              </div>
            </div>
          </aside>
        </div>
      </main>
    </SidebarLayout>
  )
}

export default Interview
