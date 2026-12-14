import { useCallback, useEffect, useRef, useState } from 'react'

export interface MediaProctorState {
  stream: MediaStream | null
  isChecking: boolean
  hasAccess: boolean
  cameraActive: boolean
  micActive: boolean
  micLevel: number
  error: string
  cameraClosedReason: string
  requestAccess: () => Promise<boolean>
  stopMedia: () => void
}

interface UseMediaProctorOptions {
  enforceActive?: boolean
  onCameraClosed?: (reason: string) => void
}

function stopStreamTracks(mediaStream: MediaStream | null) {
  if (!mediaStream) return
  mediaStream.getTracks().forEach((track) => {
    track.onended = null
    track.onmute = null
    track.onunmute = null
    track.enabled = false
    track.stop()
  })
}

export default function useMediaProctor(
  options: UseMediaProctorOptions = {}
): MediaProctorState {
  const { enforceActive = false, onCameraClosed } = options

  const [stream, setStream] = useState<MediaStream | null>(null)
  const [isChecking, setIsChecking] = useState(false)
  const [cameraActive, setCameraActive] = useState(false)
  const [micActive, setMicActive] = useState(false)
  const [micLevel, setMicLevel] = useState(0)
  const [error, setError] = useState('')
  const [cameraClosedReason, setCameraClosedReason] = useState('')

  const streamRef = useRef<MediaStream | null>(null)
  const audioCtxRef = useRef<AudioContext | null>(null)
  const rafRef = useRef<number | null>(null)
  const muteTimerRef = useRef<ReturnType<typeof setTimeout> | null>(null)
  const enforceRef = useRef(enforceActive)
  const onCameraClosedRef = useRef(onCameraClosed)
  const closedTriggeredRef = useRef(false)
  const mountedRef = useRef(true)
  const requestSeqRef = useRef(0)

  useEffect(() => {
    enforceRef.current = enforceActive
  }, [enforceActive])

  useEffect(() => {
    onCameraClosedRef.current = onCameraClosed
  }, [onCameraClosed])

  const cleanupAudioMeter = useCallback(() => {
    if (rafRef.current !== null) {
      cancelAnimationFrame(rafRef.current)
      rafRef.current = null
    }
    if (audioCtxRef.current) {
      audioCtxRef.current.close().catch(() => {})
      audioCtxRef.current = null
    }
    if (mountedRef.current) {
      setMicLevel(0)
    }
  }, [])

  const stopMedia = useCallback(() => {
    // Invalidate any in-flight getUserMedia request so it immediately stops if it resolves later
    requestSeqRef.current += 1

    if (muteTimerRef.current) {
      clearTimeout(muteTimerRef.current)
      muteTimerRef.current = null
    }
    cleanupAudioMeter()

    stopStreamTracks(streamRef.current)
    streamRef.current = null

    if (mountedRef.current) {
      setStream(null)
      setCameraActive(false)
      setMicActive(false)
    }
  }, [cleanupAudioMeter])

  const handleUnexpectedCameraClose = useCallback(
    (reason: string) => {
      if (closedTriggeredRef.current) return
      closedTriggeredRef.current = true
      stopMedia()
      if (mountedRef.current) {
        setCameraClosedReason(reason)
      }
      if (enforceRef.current) {
        onCameraClosedRef.current?.(reason)
      }
    },
    [stopMedia]
  )

  const startAudioMeter = useCallback(
    (mediaStream: MediaStream) => {
      cleanupAudioMeter()
      const audioTracks = mediaStream.getAudioTracks()
      if (audioTracks.length === 0) return

      try {
        const AudioCtx =
          window.AudioContext ||
          (window as unknown as { webkitAudioContext: typeof AudioContext }).webkitAudioContext
        if (!AudioCtx) return

        const ctx = new AudioCtx()
        const analyser = ctx.createAnalyser()
        analyser.fftSize = 256
        const source = ctx.createMediaStreamSource(mediaStream)
        source.connect(analyser)

        audioCtxRef.current = ctx
        const data = new Uint8Array(analyser.frequencyBinCount)

        const update = () => {
          if (!streamRef.current || !mountedRef.current) return
          analyser.getByteFrequencyData(data)
          let sum = 0
          for (let i = 0; i < data.length; i++) {
            sum += data[i]
          }
          const avg = sum / data.length
          setMicLevel(Math.min(100, Math.round((avg / 90) * 100)))
          rafRef.current = requestAnimationFrame(update)
        }
        rafRef.current = requestAnimationFrame(update)
      } catch {
        // Audio metering is optional; mic track state still works
      }
    },
    [cleanupAudioMeter]
  )

  const requestAccess = useCallback(async (): Promise<boolean> => {
    if (!navigator.mediaDevices || !navigator.mediaDevices.getUserMedia) {
      if (mountedRef.current) {
        setError('Camera and microphone access is not supported in this browser.')
      }
      return false
    }

    stopMedia()
    const requestSeq = ++requestSeqRef.current

    try {
      if (mountedRef.current) {
        setIsChecking(true)
        setError('')
        setCameraClosedReason('')
      }
      closedTriggeredRef.current = false

      const mediaStream = await navigator.mediaDevices.getUserMedia({
        video: {
          width: { ideal: 640 },
          height: { ideal: 480 },
          facingMode: 'user',
        },
        audio: {
          echoCancellation: true,
          noiseSuppression: true,
        },
      })

      // If unmounted or cancelled/stopped while waiting for browser prompt, release hardware immediately
      if (!mountedRef.current || requestSeq !== requestSeqRef.current) {
        stopStreamTracks(mediaStream)
        return false
      }

      const videoTrack = mediaStream.getVideoTracks()[0]
      const audioTrack = mediaStream.getAudioTracks()[0]

      if (!videoTrack || videoTrack.readyState !== 'live') {
        stopStreamTracks(mediaStream)
        setError('No active camera feed detected. Please connect and enable your camera.')
        return false
      }

      if (!audioTrack || audioTrack.readyState !== 'live') {
        stopStreamTracks(mediaStream)
        setError('No active microphone detected. Please connect and allow your microphone.')
        return false
      }

      videoTrack.onended = () => {
        handleUnexpectedCameraClose('Camera was disconnected or turned off.')
      }

      videoTrack.onmute = () => {
        if (muteTimerRef.current) clearTimeout(muteTimerRef.current)
        muteTimerRef.current = setTimeout(() => {
          if (videoTrack.muted || videoTrack.readyState !== 'live') {
            handleUnexpectedCameraClose('Camera feed was muted or blocked.')
          }
        }, 2000)
      }

      videoTrack.onunmute = () => {
        if (muteTimerRef.current) {
          clearTimeout(muteTimerRef.current)
          muteTimerRef.current = null
        }
      }

      audioTrack.onended = () => {
        if (mountedRef.current) {
          setMicActive(false)
          setError('Microphone connection was lost.')
        }
      }

      streamRef.current = mediaStream
      setStream(mediaStream)
      setCameraActive(true)
      setMicActive(true)
      startAudioMeter(mediaStream)
      return true
    } catch (err) {
      if (!mountedRef.current || requestSeq !== requestSeqRef.current) {
        return false
      }
      const name = err instanceof DOMException ? err.name : ''
      if (name === 'NotAllowedError' || name === 'PermissionDeniedError') {
        setError(
          'Camera and microphone permissions were denied. Please allow access in your browser address bar and try again.'
        )
      } else if (name === 'NotFoundError' || name === 'DevicesNotFoundError') {
        setError('No camera or microphone found. Please connect both devices to continue.')
      } else if (name === 'NotReadableError' || name === 'TrackStartError') {
        setError(
          'Your camera or microphone is currently in use by another application. Close the other app and retry.'
        )
      } else {
        setError('Unable to access camera and microphone. Please check device permissions.')
      }
      setCameraActive(false)
      setMicActive(false)
      return false
    } finally {
      if (mountedRef.current && requestSeq === requestSeqRef.current) {
        setIsChecking(false)
      }
    }
  }, [handleUnexpectedCameraClose, startAudioMeter, stopMedia])

  // Heartbeat check to detect closed/disabled camera tracks during active interview
  useEffect(() => {
    if (!enforceActive || !stream) return

    const interval = setInterval(() => {
      const videoTrack = stream.getVideoTracks()[0]
      if (!videoTrack || videoTrack.readyState !== 'live' || !videoTrack.enabled) {
        handleUnexpectedCameraClose('Camera is closed or unavailable.')
      }
    }, 1500)

    return () => clearInterval(interval)
  }, [enforceActive, stream, handleUnexpectedCameraClose])

  // Clean up tracks on unmount or tab close/navigation
  useEffect(() => {
    mountedRef.current = true
    const handlePageExit = () => {
      stopMedia()
    }
    window.addEventListener('pagehide', handlePageExit)
    window.addEventListener('beforeunload', handlePageExit)

    return () => {
      mountedRef.current = false
      window.removeEventListener('pagehide', handlePageExit)
      window.removeEventListener('beforeunload', handlePageExit)
      stopMedia()
    }
  }, [stopMedia])

  return {
    stream,
    isChecking,
    hasAccess: cameraActive && micActive,
    cameraActive,
    micActive,
    micLevel,
    error,
    cameraClosedReason,
    requestAccess,
    stopMedia,
  }
}
