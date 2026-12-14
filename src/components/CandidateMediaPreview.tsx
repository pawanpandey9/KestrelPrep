import { useEffect, useRef } from 'react'

interface CandidateMediaPreviewProps {
  stream: MediaStream | null
  cameraActive: boolean
  micActive: boolean
  micLevel: number
  isChecking: boolean
  error?: string
  onRetry?: () => void
  compact?: boolean
}

function CandidateMediaPreview({
  stream,
  cameraActive,
  micActive,
  micLevel,
  isChecking,
  error,
  onRetry,
  compact = false,
}: CandidateMediaPreviewProps) {
  const videoRef = useRef<HTMLVideoElement | null>(null)

  useEffect(() => {
    const videoEl = videoRef.current
    if (!videoEl) return

    if (stream && cameraActive) {
      videoEl.srcObject = stream
      videoEl.play().catch(() => {})
    } else {
      videoEl.pause()
      videoEl.srcObject = null
    }

    return () => {
      videoEl.pause()
      videoEl.srcObject = null
    }
  }, [stream, cameraActive])

  return (
    <div className="rounded-3xl border border-slate-200 bg-white p-4 shadow-sm dark:border-slate-800 dark:bg-slate-900">
      <div className="mb-3 flex items-center justify-between gap-2">
        <div className="flex items-center gap-2">
          <span
            className={`h-2.5 w-2.5 rounded-full ${
              cameraActive ? 'bg-emerald-500 animate-pulse' : 'bg-red-500'
            }`}
          />
          <h3 className="text-xs font-bold uppercase tracking-wider text-slate-700 dark:text-slate-200">
            Candidate Camera &amp; Mic
          </h3>
        </div>

        <div className="flex items-center gap-1.5">
          <span
            className={`rounded-full px-2 py-0.5 text-[10px] font-semibold ${
              cameraActive
                ? 'bg-emerald-100 text-emerald-700 dark:bg-emerald-950/60 dark:text-emerald-300'
                : 'bg-red-100 text-red-700 dark:bg-red-950/60 dark:text-red-300'
            }`}
          >
            {cameraActive ? 'Cam On' : 'Cam Off'}
          </span>
          <span
            className={`rounded-full px-2 py-0.5 text-[10px] font-semibold ${
              micActive
                ? 'bg-emerald-100 text-emerald-700 dark:bg-emerald-950/60 dark:text-emerald-300'
                : 'bg-red-100 text-red-700 dark:bg-red-950/60 dark:text-red-300'
            }`}
          >
            {micActive ? 'Mic On' : 'Mic Off'}
          </span>
        </div>
      </div>

      <div
        className={`relative overflow-hidden rounded-2xl border border-slate-800 bg-slate-950 ${
          compact ? 'aspect-video' : 'aspect-video max-h-60 w-full'
        }`}
      >
        {cameraActive && stream ? (
          <video
            ref={videoRef}
            autoPlay
            playsInline
            muted
            className="h-full w-full -scale-x-100 object-cover"
          />
        ) : (
          <div className="flex h-full w-full flex-col items-center justify-center p-4 text-center">
            <span className="text-2xl">📷</span>
            <p className="mt-2 text-xs font-medium text-slate-300">
              {isChecking ? 'Requesting camera & microphone...' : 'Camera feed inactive'}
            </p>
          </div>
        )}

        {cameraActive && (
          <div className="absolute bottom-2 left-2 rounded-lg bg-slate-950/75 px-2 py-1 text-[10px] font-semibold text-emerald-300 backdrop-blur-sm">
            ● LIVE PROCTORED
          </div>
        )}
      </div>

      {/* Microphone input level bar */}
      <div className="mt-3">
        <div className="mb-1 flex items-center justify-between text-[11px] text-slate-500 dark:text-slate-400">
          <span>Microphone input level</span>
          <span>{micActive ? `${micLevel}%` : 'Inactive'}</span>
        </div>
        <div className="h-1.5 w-full overflow-hidden rounded-full bg-slate-100 dark:bg-slate-800">
          <div
            className="h-full rounded-full bg-emerald-500 transition-all duration-100"
            style={{ width: `${micActive ? Math.max(4, micLevel) : 0}%` }}
          />
        </div>
      </div>

      {error && (
        <div className="mt-3 rounded-xl border border-red-200 bg-red-50 p-3 text-xs text-red-700 dark:border-red-900/60 dark:bg-red-950/40 dark:text-red-300">
          {error}
        </div>
      )}

      {onRetry && !cameraActive && (
        <button
          type="button"
          onClick={onRetry}
          disabled={isChecking}
          className="mt-3 w-full rounded-xl bg-blue-600 px-4 py-2 text-xs font-semibold text-white transition hover:bg-blue-700 disabled:opacity-50"
        >
          {isChecking ? 'Checking devices...' : 'Enable Camera & Microphone'}
        </button>
      )}
    </div>
  )
}

export default CandidateMediaPreview
