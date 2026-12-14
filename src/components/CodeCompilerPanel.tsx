import { useEffect, useRef, useState } from 'react'
import { apiFetch } from '../utils/api'

interface LanguageOption {
  id: string
  label: string
  extension: string
  available: boolean
  version?: string
}

interface CompileRunResult {
  success: boolean
  language: string
  stdout: string
  stderr: string
  compileOutput: string
  exitCode: number
  executionTimeMs: number
  timedOut: boolean
  runtimeAvailable: boolean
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

interface CodeCompilerPanelProps {
  role: string
  question: string
  disabled?: boolean
  isMuted: boolean
  onSpeak: (text: string) => void
  onInsertIntoAnswer: (formattedCode: string) => void
  onSubmitCodeAnswer: (formattedCode: string) => Promise<void>
  onReviewLoadingChange?: (loading: boolean) => void
  resetSignal: number
}

const DEFAULT_LANGUAGES: LanguageOption[] = [
  { id: 'javascript', label: 'JavaScript (Node.js)', extension: 'js', available: true },
  { id: 'typescript', label: 'TypeScript', extension: 'ts', available: true },
  { id: 'java', label: 'Java', extension: 'java', available: true },
  { id: 'python', label: 'Python', extension: 'py', available: false },
  { id: 'cpp', label: 'C++ (g++)', extension: 'cpp', available: false },
  { id: 'c', label: 'C (gcc)', extension: 'c', available: false },
]

const STARTER_TEMPLATES: Record<string, string> = {
  javascript: `// Write your JavaScript solution here
function solve(input) {
  return "Hello from KestrelPrep Compiler!";
}

console.log(solve());
`,
  typescript: `// Write your TypeScript solution here
function solve(nums: number[], target: number): number[] {
  const seen = new Map<number, number>();
  for (let i = 0; i < nums.length; i++) {
    const need = target - nums[i];
    if (seen.has(need)) return [seen.get(need)!, i];
    seen.set(nums[i], i);
  }
  return [];
}

console.log(JSON.stringify(solve([2, 7, 11, 15], 9)));
`,
  java: `import java.util.*;

public class Main {
    public static void main(String[] args) {
        System.out.println("Hello from KestrelPrep Java Compiler!");
    }
}
`,
  python: `# Write your Python solution here
def solve():
    print("Hello from KestrelPrep Python!")

if __name__ == "__main__":
    solve()
`,
  cpp: `#include <iostream>
using namespace std;

int main() {
    cout << "Hello from KestrelPrep C++!" << endl;
    return 0;
}
`,
  c: `#include <stdio.h>

int main() {
    printf("Hello from KestrelPrep C!\\n");
    return 0;
}
`,
}

function runJavaScriptInBrowserFallback(code: string): Promise<CompileRunResult> {
  return new Promise((resolve) => {
    const start = performance.now()
    const workerCode = `
      self.onmessage = function(e) {
        const logs = [];
        const errs = [];
        const formatArg = (v) => {
          if (typeof v === 'string') return v;
          try { return JSON.stringify(v); } catch { return String(v); }
        };
        const console = {
          log: (...args) => logs.push(args.map(formatArg).join(' ')),
          info: (...args) => logs.push(args.map(formatArg).join(' ')),
          warn: (...args) => errs.push(args.map(formatArg).join(' ')),
          error: (...args) => errs.push(args.map(formatArg).join(' ')),
        };
        try {
          const fn = new Function('console', e.data);
          fn(console);
          self.postMessage({ ok: true, stdout: logs.join('\\n'), stderr: errs.join('\\n') });
        } catch (err) {
          errs.push(err && err.stack ? err.stack : String(err));
          self.postMessage({ ok: false, stdout: logs.join('\\n'), stderr: errs.join('\\n') });
        }
      };
    `
    const blob = new Blob([workerCode], { type: 'application/javascript' })
    const url = URL.createObjectURL(blob)
    const worker = new Worker(url)

    const timeout = setTimeout(() => {
      worker.terminate()
      URL.revokeObjectURL(url)
      resolve({
        success: false,
        language: 'javascript',
        stdout: '',
        stderr: 'Execution timed out after 5 seconds.',
        compileOutput: '',
        exitCode: -1,
        executionTimeMs: Math.round(performance.now() - start),
        timedOut: true,
        runtimeAvailable: true,
      })
    }, 5000)

    worker.onmessage = (event) => {
      clearTimeout(timeout)
      worker.terminate()
      URL.revokeObjectURL(url)
      const data = event.data as { ok: boolean; stdout: string; stderr: string }
      resolve({
        success: data.ok,
        language: 'javascript',
        stdout: data.stdout,
        stderr: data.stderr,
        compileOutput: '',
        exitCode: data.ok ? 0 : 1,
        executionTimeMs: Math.round(performance.now() - start),
        timedOut: false,
        runtimeAvailable: true,
      })
    }

    worker.onerror = (err) => {
      clearTimeout(timeout)
      worker.terminate()
      URL.revokeObjectURL(url)
      resolve({
        success: false,
        language: 'javascript',
        stdout: '',
        stderr: err.message || 'JavaScript execution failed.',
        compileOutput: '',
        exitCode: 1,
        executionTimeMs: Math.round(performance.now() - start),
        timedOut: false,
        runtimeAvailable: true,
      })
    }

    worker.postMessage(code)
  })
}

function CodeCompilerPanel({
  role,
  question,
  disabled = false,
  isMuted,
  onSpeak,
  onInsertIntoAnswer,
  onSubmitCodeAnswer,
  onReviewLoadingChange,
  resetSignal,
}: CodeCompilerPanelProps) {
  const [languages, setLanguages] = useState<LanguageOption[]>(DEFAULT_LANGUAGES)
  const [selectedLanguage, setSelectedLanguage] = useState<string>('javascript')
  const [codeByLanguage, setCodeByLanguage] = useState<Record<string, string>>(() => ({
    ...STARTER_TEMPLATES,
  }))
  const [stdin, setStdin] = useState('')
  const [showStdin, setShowStdin] = useState(false)

  const [isRunning, setIsRunning] = useState(false)
  const [runResult, setRunResult] = useState<CompileRunResult | null>(null)
  const [runError, setRunError] = useState('')

  const [isReviewingCode, setIsReviewingCode] = useState(false)
  const [codeReview, setCodeReview] = useState<CodeReview | null>(null)
  const [codeReviewError, setCodeReviewError] = useState('')

  const [isSubmittingCode, setIsSubmittingCode] = useState(false)

  const editorRef = useRef<HTMLTextAreaElement | null>(null)
  const gutterRef = useRef<HTMLDivElement | null>(null)

  const code = codeByLanguage[selectedLanguage] ?? ''
  const lineCount = Math.max(1, code.split('\n').length)
  const activeLangMeta = languages.find((l) => l.id === selectedLanguage)

  useEffect(() => {
    let active = true
    const loadLanguages = async () => {
      try {
        const res = await apiFetch('/api/interview/compiler/languages')
        if (!res.ok) return
        const data = (await res.json()) as LanguageOption[]
        if (active && Array.isArray(data) && data.length > 0) {
          setLanguages(
            data.map((lang) =>
              lang.id === 'javascript' ? { ...lang, available: true } : lang
            )
          )
        }
      } catch {
        // Keep defaults if offline
      }
    }
    loadLanguages()
    return () => {
      active = false
    }
  }, [])

  useEffect(() => {
    setRunResult(null)
    setRunError('')
    setCodeReview(null)
    setCodeReviewError('')
  }, [resetSignal])

  const updateCode = (nextCode: string) => {
    setCodeByLanguage((prev) => ({
      ...prev,
      [selectedLanguage]: nextCode,
    }))
  }

  const handleResetTemplate = () => {
    updateCode(STARTER_TEMPLATES[selectedLanguage] ?? '')
    setRunResult(null)
    setRunError('')
  }

  const handleRunCode = async () => {
    if (!code.trim()) {
      setRunError('Please write some code before compiling or running.')
      return
    }

    try {
      setIsRunning(true)
      setRunError('')
      setRunResult(null)

      const response = await apiFetch('/api/interview/compiler/run', {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json',
        },
        body: JSON.stringify({
          language: selectedLanguage,
          code,
          stdin,
        }),
      })

      if (!response.ok) {
        const errData = await response.json().catch(() => ({}))
        throw new Error(errData.message || errData.error || 'Failed to execute code.')
      }

      const data = (await response.json()) as CompileRunResult
      if (!data.runtimeAvailable && selectedLanguage === 'javascript') {
        const fallbackResult = await runJavaScriptInBrowserFallback(code)
        setRunResult(fallbackResult)
        return
      }
      setRunResult(data)
    } catch (err) {
      if (selectedLanguage === 'javascript') {
        const fallbackResult = await runJavaScriptInBrowserFallback(code)
        setRunResult(fallbackResult)
        return
      }
      setRunError(err instanceof Error ? err.message : 'Unable to run code.')
    } finally {
      setIsRunning(false)
    }
  }

  const handleGeminiCodeReview = async () => {
    if (!code.trim()) {
      setCodeReviewError('Please write some code in the compiler first.')
      return
    }

    try {
      setIsReviewingCode(true)
      onReviewLoadingChange?.(true)
      setCodeReviewError('')
      setCodeReview(null)

      const response = await apiFetch('/api/interview/compiler/review', {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json',
        },
        body: JSON.stringify({
          role,
          question,
          language: selectedLanguage,
          code,
        }),
      })

      if (!response.ok) {
        const errData = await response.json().catch(() => ({}))
        throw new Error(errData.message || errData.error || 'Failed to review code with Gemini AI.')
      }

      const data = await response.json()
      const parsed: CodeReview =
        typeof data.review === 'string' ? JSON.parse(data.review) : data.review

      setCodeReview(parsed)
      if (parsed.summary && !isMuted) {
        onSpeak(`Gemini Code Review: ${parsed.summary}`)
      }
    } catch (err) {
      setCodeReviewError(err instanceof Error ? err.message : 'Unable to review code.')
    } finally {
      setIsReviewingCode(false)
      onReviewLoadingChange?.(false)
    }
  }

  const formatSubmissionPayload = () => {
    const ext = activeLangMeta?.extension || selectedLanguage
    let payload = `\`\`\`${ext}\n${code.trimEnd()}\n\`\`\``
    if (runResult) {
      const outputParts: string[] = []
      if (runResult.stdout?.trim()) {
        outputParts.push(`Stdout:\n${runResult.stdout.trimEnd()}`)
      }
      if (runResult.compileOutput?.trim()) {
        outputParts.push(`Compiler Output:\n${runResult.compileOutput.trimEnd()}`)
      }
      if (runResult.stderr?.trim()) {
        outputParts.push(`Stderr:\n${runResult.stderr.trimEnd()}`)
      }
      if (outputParts.length > 0) {
        payload += `\n\nExecution Output (${runResult.success ? 'Success' : `Exit ${runResult.exitCode}`}):\n\`\`\`text\n${outputParts.join('\n\n')}\n\`\`\``
      }
    }
    return payload
  }

  const handleSubmitFromCompiler = async () => {
    if (!code.trim() || disabled || isSubmittingCode) return
    try {
      setIsSubmittingCode(true)
      await onSubmitCodeAnswer(formatSubmissionPayload())
    } finally {
      setIsSubmittingCode(false)
    }
  }

  const handleEditorKeyDown = (e: React.KeyboardEvent<HTMLTextAreaElement>) => {
    if ((e.ctrlKey || e.metaKey) && e.key === 'Enter') {
      e.preventDefault()
      handleRunCode()
      return
    }

    if (e.key === 'Tab') {
      e.preventDefault()
      const target = e.currentTarget
      const start = target.selectionStart
      const end = target.selectionEnd
      const nextValue = code.slice(0, start) + '  ' + code.slice(end)
      updateCode(nextValue)
      requestAnimationFrame(() => {
        if (editorRef.current) {
          editorRef.current.selectionStart = start + 2
          editorRef.current.selectionEnd = start + 2
        }
      })
    }
  }

  const syncScroll = () => {
    if (editorRef.current && gutterRef.current) {
      gutterRef.current.scrollTop = editorRef.current.scrollTop
    }
  }

  return (
    <section className="rounded-3xl border border-slate-200 bg-white p-6 shadow-sm dark:border-slate-800 dark:bg-slate-900">
      {/* HEADER */}
      <div className="flex flex-col gap-3 border-b border-slate-100 pb-4 dark:border-slate-800 sm:flex-row sm:items-center sm:justify-between">
        <div className="flex items-center gap-2.5">
          <div className="flex h-9 w-9 items-center justify-center rounded-xl bg-blue-500/10 font-mono text-sm font-bold text-blue-600 dark:text-blue-400">
            {'</>'}
          </div>
          <div>
            <h3 className="flex items-center gap-2 text-sm font-bold text-slate-900 dark:text-white">
              <span>Built-in Code Compiler</span>
              <span className="rounded-full bg-emerald-100 px-2 py-0.5 text-[10px] font-semibold text-emerald-700 dark:bg-emerald-950/60 dark:text-emerald-300">
                Ready
              </span>
            </h3>
            <p className="text-xs text-slate-400">
              Write, compile, test, and submit code directly when needed (Ctrl+Enter to run)
            </p>
          </div>
        </div>

        <div className="flex flex-wrap items-center gap-2">
          <select
            aria-label="Compiler language"
            value={selectedLanguage}
            onChange={(e) => {
              setSelectedLanguage(e.target.value)
              setRunResult(null)
              setRunError('')
            }}
            disabled={disabled || isRunning}
            className="rounded-xl border border-slate-200 bg-slate-50 px-3 py-1.5 text-xs font-semibold text-slate-700 outline-none transition focus:border-blue-500 dark:border-slate-700 dark:bg-slate-800 dark:text-slate-200"
          >
            {languages.map((lang) => (
              <option key={lang.id} value={lang.id}>
                {lang.label}{lang.available ? '' : ' (Not installed)'}
              </option>
            ))}
          </select>

          <button
            type="button"
            onClick={() => setShowStdin((prev) => !prev)}
            className={`rounded-xl border px-2.5 py-1.5 text-xs font-semibold transition ${
              showStdin
                ? 'border-blue-300 bg-blue-50 text-blue-700 dark:border-blue-800 dark:bg-blue-950/40 dark:text-blue-300'
                : 'border-slate-200 bg-white text-slate-600 hover:bg-slate-50 dark:border-slate-700 dark:bg-slate-800 dark:text-slate-300'
            }`}
          >
            stdin
          </button>

          <button
            type="button"
            onClick={handleResetTemplate}
            disabled={disabled || isRunning}
            className="rounded-xl border border-slate-200 bg-white px-2.5 py-1.5 text-xs font-semibold text-slate-600 transition hover:bg-slate-50 disabled:opacity-50 dark:border-slate-700 dark:bg-slate-800 dark:text-slate-300"
          >
            Reset
          </button>
        </div>
      </div>

      {/* RUNTIME NOTICE IF UNAVAILABLE */}
      {activeLangMeta && !activeLangMeta.available && (
        <div className="mt-3 rounded-xl border border-amber-200 bg-amber-50 px-3.5 py-2.5 text-xs text-amber-800 dark:border-amber-900/60 dark:bg-amber-950/30 dark:text-amber-300">
          <strong>{activeLangMeta.label}</strong> compiler/runtime is not detected on the backend server. You can still write & submit code, or switch to an available language (such as JavaScript, TypeScript, or Java).
        </div>
      )}

      {/* CODE EDITOR WITH LINE NUMBERS */}
      <div className="mt-4 overflow-hidden rounded-2xl border border-slate-800 bg-slate-950">
        <div className="flex items-center justify-between border-b border-slate-800 bg-slate-900/80 px-4 py-2 text-[11px] text-slate-400">
          <span className="font-mono">
            solution.{activeLangMeta?.extension || 'txt'}
            {activeLangMeta?.version ? ` · ${activeLangMeta.version}` : ''}
          </span>
          <span>{lineCount} lines · {code.length} chars</span>
        </div>

        <div className="flex h-64 overflow-hidden">
          <div
            ref={gutterRef}
            aria-hidden="true"
            className="w-11 shrink-0 select-none overflow-hidden border-r border-slate-800 bg-slate-900/50 py-3 pr-2.5 text-right font-mono text-xs leading-6 text-slate-500"
          >
            {Array.from({ length: lineCount }, (_, idx) => (
              <div key={idx}>{idx + 1}</div>
            ))}
          </div>

          <textarea
            ref={editorRef}
            aria-label="Code editor"
            value={code}
            onChange={(e) => updateCode(e.target.value)}
            onKeyDown={handleEditorKeyDown}
            onScroll={syncScroll}
            disabled={disabled}
            spellCheck={false}
            autoCapitalize="off"
            autoComplete="off"
            autoCorrect="off"
            placeholder="Write your code solution here..."
            className="h-full w-full resize-none bg-transparent p-3 font-mono text-xs leading-6 text-slate-100 outline-none placeholder:text-slate-600 disabled:cursor-not-allowed disabled:opacity-60"
          />
        </div>
      </div>

      {/* OPTIONAL STDIN */}
      {showStdin && (
        <div className="mt-3">
          <label className="mb-1 block text-[11px] font-semibold uppercase tracking-wider text-slate-500 dark:text-slate-400">
            Standard Input (stdin)
          </label>
          <textarea
            value={stdin}
            onChange={(e) => setStdin(e.target.value)}
            disabled={disabled}
            rows={2}
            placeholder="Enter test input passed to your program's stdin..."
            className="w-full resize-none rounded-xl border border-slate-200 bg-slate-50 p-3 font-mono text-xs text-slate-800 outline-none focus:border-blue-500 dark:border-slate-700 dark:bg-slate-950 dark:text-slate-200"
          />
        </div>
      )}

      {/* ACTION BAR */}
      <div className="mt-4 flex flex-wrap items-center justify-between gap-2">
        <div className="flex flex-wrap items-center gap-2">
          <button
            type="button"
            onClick={handleRunCode}
            disabled={isRunning || !code.trim()}
            className="flex items-center gap-1.5 rounded-xl bg-emerald-600 px-4 py-2 text-xs font-semibold text-white shadow-sm transition hover:bg-emerald-700 disabled:cursor-not-allowed disabled:opacity-50"
          >
            <span>{isRunning ? '⏳' : '▶'}</span>
            <span>{isRunning ? 'Compiling & Running...' : 'Run & Compile'}</span>
          </button>

          <button
            type="button"
            onClick={handleGeminiCodeReview}
            disabled={isReviewingCode || !code.trim()}
            className="flex items-center gap-1.5 rounded-xl bg-linear-to-r from-blue-600 to-indigo-600 px-3.5 py-2 text-xs font-semibold text-white shadow-sm transition hover:from-blue-700 hover:to-indigo-700 disabled:cursor-not-allowed disabled:opacity-50"
          >
            <span>✨</span>
            <span>{isReviewingCode ? 'Reviewing...' : 'AI Code Review'}</span>
          </button>
        </div>

        <div className="flex flex-wrap items-center gap-2">
          <button
            type="button"
            onClick={() => onInsertIntoAnswer(formatSubmissionPayload())}
            disabled={disabled || !code.trim()}
            className="rounded-xl border border-slate-200 bg-white px-3 py-2 text-xs font-semibold text-slate-700 transition hover:bg-slate-50 disabled:cursor-not-allowed disabled:opacity-50 dark:border-slate-700 dark:bg-slate-800 dark:text-slate-200 dark:hover:bg-slate-700"
          >
            + Attach to Answer
          </button>

          <button
            type="button"
            onClick={handleSubmitFromCompiler}
            disabled={disabled || isSubmittingCode || !code.trim()}
            className="rounded-xl bg-slate-950 px-4 py-2 text-xs font-semibold text-white transition hover:bg-slate-800 disabled:cursor-not-allowed disabled:opacity-40 dark:bg-white dark:text-slate-950 dark:hover:bg-slate-200"
          >
            {isSubmittingCode ? 'Submitting...' : 'Submit Code as Answer →'}
          </button>
        </div>
      </div>

      {/* RUN ERROR */}
      {runError && (
        <div className="mt-3 rounded-xl border border-red-200 bg-red-50 p-3 text-xs text-red-700 dark:border-red-900 dark:bg-red-950/40 dark:text-red-300">
          {runError}
        </div>
      )}

      {/* COMPILER OUTPUT CONSOLE */}
      {runResult && (
        <div className="mt-4 overflow-hidden rounded-2xl border border-slate-800 bg-slate-950">
          <div className="flex items-center justify-between border-b border-slate-800 bg-slate-900/90 px-4 py-2 text-xs">
            <div className="flex items-center gap-2">
              <span
                className={`rounded-full px-2 py-0.5 text-[10px] font-bold ${
                  runResult.success
                    ? 'bg-emerald-500/20 text-emerald-300'
                    : 'bg-red-500/20 text-red-300'
                }`}
              >
                {runResult.timedOut
                  ? 'Timed Out'
                  : runResult.success
                  ? 'Executed Successfully'
                  : runResult.compileOutput && !runResult.stdout && !runResult.stderr
                  ? 'Compilation Error'
                  : `Failed (Exit ${runResult.exitCode})`}
              </span>
              <span className="font-mono text-[11px] text-slate-400">
                {runResult.executionTimeMs} ms
              </span>
            </div>
            <button
              type="button"
              onClick={() => setRunResult(null)}
              className="text-[11px] text-slate-400 hover:text-slate-200"
            >
              Clear
            </button>
          </div>

          <div className="max-h-52 space-y-2 overflow-auto p-4 font-mono text-xs leading-relaxed">
            {runResult.compileOutput && (
              <div>
                <p className="mb-1 text-[10px] font-bold uppercase tracking-wider text-amber-400">
                  Compiler Output
                </p>
                <pre className="whitespace-pre-wrap text-amber-200">{runResult.compileOutput}</pre>
              </div>
            )}

            {runResult.stdout && (
              <div>
                <p className="mb-1 text-[10px] font-bold uppercase tracking-wider text-emerald-400">
                  Stdout
                </p>
                <pre className="whitespace-pre-wrap text-slate-100">{runResult.stdout}</pre>
              </div>
            )}

            {runResult.stderr && (
              <div>
                <p className="mb-1 text-[10px] font-bold uppercase tracking-wider text-red-400">
                  Stderr
                </p>
                <pre className="whitespace-pre-wrap text-red-300">{runResult.stderr}</pre>
              </div>
            )}

            {!runResult.compileOutput && !runResult.stdout && !runResult.stderr && (
              <p className="text-slate-500 italic">(Program exited with no output)</p>
            )}
          </div>
        </div>
      )}

      {/* GEMINI CODE REVIEW ERROR */}
      {codeReviewError && (
        <div className="mt-3 rounded-xl border border-red-200 bg-red-50 p-3 text-xs text-red-700 dark:border-red-900 dark:bg-red-950/40 dark:text-red-300">
          {codeReviewError}
        </div>
      )}

      {/* GEMINI CODE REVIEW RESULTS */}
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

            <div className="flex shrink-0 flex-col gap-1 text-right">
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
                <p className="text-[11px] font-bold uppercase tracking-wider text-emerald-700 dark:text-emerald-400">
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
                <p className="text-[11px] font-bold uppercase tracking-wider text-amber-700 dark:text-amber-400">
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
  )
}

export default CodeCompilerPanel
