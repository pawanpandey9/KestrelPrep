import { useEffect, useState } from 'react'
import SidebarLayout from '../components/SidebarLayout'
import { apiFetch } from '../utils/api'

interface Question {
  id?: string
  question: string
  role: string
  difficulty: string
  interviewType: string
}

function AdminQuestionBank() {
  const [questions, setQuestions] = useState<Question[]>([])
  const [error, setError] = useState('')

  useEffect(() => {
    const loadQuestions = async () => {
      try {
        const response = await apiFetch('/api/admin/questions')

        if (!response.ok) {
          throw new Error('Unable to load the question bank.')
        }

        const data = await response.json()
        setQuestions(data)
      } catch (loadError) {
        setError(
          loadError instanceof Error
            ? loadError.message
            : 'Unable to load the question bank.'
        )
      }
    }

    loadQuestions()
  }, [])

  return (
    <SidebarLayout>
      <main className="mx-auto max-w-5xl px-6 py-10">
        <h1 className="text-3xl font-bold">Question bank</h1>
        <p className="mt-2 text-slate-500 dark:text-slate-400">
          Admin-managed interview questions.
        </p>

        {error && (
          <p className="mt-6 text-sm text-red-500">{error}</p>
        )}

        <div className="mt-8 space-y-4">
          {questions.map((question) => (
            <div
              key={question.id}
              className="rounded-xl border border-slate-200 bg-white p-5 dark:border-slate-800 dark:bg-slate-900"
            >
              <p className="font-medium">{question.question}</p>
              <p className="mt-2 text-sm text-slate-500 dark:text-slate-400">
                {question.role} · {question.difficulty} · {question.interviewType}
              </p>
            </div>
          ))}
        </div>
      </main>
    </SidebarLayout>
  )
}

export default AdminQuestionBank
