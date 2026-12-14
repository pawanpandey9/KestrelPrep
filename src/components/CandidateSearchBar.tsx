import { useEffect, useRef, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { API_BASE } from '../utils/api'
import { getRoleDisplayName } from '../utils/roles'

export interface CandidateSearchResult {
  id: string
  username: string
  name: string
  targetRole?: string
  hasProfileImage?: boolean
  currentStreak: number
  totalInterviews: number
  averageScore: number
  rolesPracticed: string[]
}

interface CandidateSearchBarProps {
  className?: string
  onNavigate?: () => void
}

function CandidateSearchBar({ className = '', onNavigate }: CandidateSearchBarProps) {
  const navigate = useNavigate()
  const containerRef = useRef<HTMLDivElement>(null)

  const [query, setQuery] = useState('')
  const [results, setResults] = useState<CandidateSearchResult[]>([])
  const [open, setOpen] = useState(false)
  const [loading, setLoading] = useState(false)
  const [hasFetched, setHasFetched] = useState(false)

  useEffect(() => {
    const handleClickOutside = (event: MouseEvent) => {
      if (containerRef.current && !containerRef.current.contains(event.target as Node)) {
        setOpen(false)
      }
    }
    document.addEventListener('mousedown', handleClickOutside)
    return () => document.removeEventListener('mousedown', handleClickOutside)
  }, [])

  useEffect(() => {
    if (!open) return

    let cancelled = false
    const timer = setTimeout(async () => {
      setLoading(true)
      try {
        const res = await fetch(
          `${API_BASE}/api/candidates/search?q=${encodeURIComponent(query.trim())}`
        )
        if (!res.ok) throw new Error('Search failed')
        const data: CandidateSearchResult[] = await res.json()
        if (!cancelled) {
          setResults(Array.isArray(data) ? data : [])
          setHasFetched(true)
        }
      } catch {
        if (!cancelled) {
          setResults([])
          setHasFetched(true)
        }
      } finally {
        if (!cancelled) setLoading(false)
      }
    }, 220)

    return () => {
      cancelled = true
      clearTimeout(timer)
    }
  }, [query, open])

  const goToCandidate = (identifier: string) => {
    const clean = identifier.trim().replace(/^@/, '')
    if (!clean) return
    setOpen(false)
    setQuery('')
    onNavigate?.()
    navigate(`/candidates/${encodeURIComponent(clean)}`)
  }

  const handleKeyDown = (event: React.KeyboardEvent<HTMLInputElement>) => {
    if (event.key === 'Escape') {
      setOpen(false)
      return
    }
    if (event.key === 'Enter') {
      event.preventDefault()
      if (results.length > 0) {
        goToCandidate(results[0].username || results[0].id)
      } else if (query.trim()) {
        goToCandidate(query)
      }
    }
  }

  return (
    <div ref={containerRef} className={`relative ${className}`}>
      <div className="flex items-center gap-2 rounded-lg border border-slate-200 bg-slate-50 px-3 py-1.5 transition focus-within:border-indigo-500 focus-within:bg-white dark:border-slate-700 dark:bg-slate-900 dark:focus-within:bg-slate-950">
        <svg
          className="h-4 w-4 shrink-0 text-slate-400"
          fill="none"
          viewBox="0 0 24 24"
          stroke="currentColor"
          aria-hidden="true"
        >
          <path
            strokeLinecap="round"
            strokeLinejoin="round"
            strokeWidth={2}
            d="M21 21l-4.35-4.35M17 11a6 6 0 11-12 0 6 6 0 0112 0z"
          />
        </svg>

        <input
          type="text"
          value={query}
          onFocus={() => setOpen(true)}
          onChange={(e) => {
            setQuery(e.target.value)
            if (!open) setOpen(true)
          }}
          onKeyDown={handleKeyDown}
          placeholder="Search @username or candidate…"
          aria-label="Search candidate by username or profile"
          className="w-full min-w-0 bg-transparent text-sm text-slate-900 placeholder-slate-400 outline-none dark:text-white"
        />

        {query && (
          <button
            type="button"
            onClick={() => setQuery('')}
            aria-label="Clear search"
            className="text-xs text-slate-400 hover:text-slate-600 dark:hover:text-slate-200"
          >
            ✕
          </button>
        )}
      </div>

      {open && (
        <div className="absolute right-0 left-0 z-50 mt-2 max-h-96 overflow-y-auto rounded-xl border border-slate-200 bg-white p-1.5 shadow-xl dark:border-slate-800 dark:bg-slate-900">
          <div className="flex items-center justify-between px-2.5 py-1.5 text-[11px] font-semibold uppercase tracking-wider text-slate-400">
            <span>{query.trim() ? 'Matching Candidates' : 'Candidates'}</span>
            {loading && <span className="text-indigo-500">Searching…</span>}
          </div>

          {!loading && hasFetched && results.length === 0 ? (
            <div className="px-3 py-5 text-center">
              <p className="text-sm text-slate-500 dark:text-slate-400">
                No candidates found for “{query.trim()}”.
              </p>
              {query.trim() && (
                <button
                  type="button"
                  onClick={() => goToCandidate(query)}
                  className="mt-2 text-xs font-medium text-indigo-600 hover:underline dark:text-indigo-400"
                >
                  Open profile @{query.trim().replace(/^@/, '')} →
                </button>
              )}
            </div>
          ) : (
            <ul className="space-y-1">
              {results.map((candidate) => (
                <li key={candidate.id}>
                  <button
                    type="button"
                    onClick={() => goToCandidate(candidate.username || candidate.id)}
                    className="flex w-full items-center gap-3 rounded-lg px-2.5 py-2 text-left transition hover:bg-slate-100 dark:hover:bg-slate-800/80"
                  >
                    {candidate.hasProfileImage ? (
                      <img
                        src={`${API_BASE}/api/candidates/${encodeURIComponent(candidate.id)}/image`}
                        alt={candidate.name || candidate.username}
                        className="h-9 w-9 shrink-0 rounded-full border border-slate-200 object-cover dark:border-slate-700"
                      />
                    ) : (
                      <div className="flex h-9 w-9 shrink-0 items-center justify-center rounded-full bg-indigo-50 text-xs font-bold text-indigo-600 dark:bg-indigo-500/15 dark:text-indigo-300">
                        {(candidate.name || candidate.username || '?').charAt(0).toUpperCase()}
                      </div>
                    )}

                    <div className="min-w-0 flex-1">
                      <div className="flex items-center gap-1.5">
                        <p className="truncate text-sm font-semibold text-slate-900 dark:text-white">
                          {candidate.name || candidate.username}
                        </p>
                        <span className="truncate text-xs font-medium text-indigo-600 dark:text-indigo-400">
                          @{candidate.username}
                        </span>
                      </div>

                      <div className="mt-0.5 flex flex-wrap items-center gap-2 text-xs text-slate-500 dark:text-slate-400">
                        <span>
                          Role: {getRoleDisplayName(candidate.targetRole || candidate.rolesPracticed?.[0])}
                        </span>
                        <span>•</span>
                        <span>
                          {candidate.totalInterviews}{' '}
                          {candidate.totalInterviews === 1 ? 'interview' : 'interviews'}
                        </span>
                        {candidate.totalInterviews > 0 && (
                          <>
                            <span>•</span>
                            <span>Avg {candidate.averageScore}/10</span>
                          </>
                        )}
                      </div>
                    </div>

                    {candidate.currentStreak > 0 && (
                      <span className="shrink-0 rounded-full bg-amber-50 px-2 py-0.5 text-[11px] font-semibold text-amber-700 dark:bg-amber-500/10 dark:text-amber-300">
                        🔥 {candidate.currentStreak}d
                      </span>
                    )}
                  </button>
                </li>
              ))}
            </ul>
          )}
        </div>
      )}
    </div>
  )
}

export default CandidateSearchBar
