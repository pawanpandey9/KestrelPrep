import { useCallback, useEffect, useRef, useState } from 'react'

export interface VoiceOption {
  voice: SpeechSynthesisVoice
  name: string
  lang: string
  isDefault: boolean
}

interface UseSpeechSynthesisReturn {
  speak: (text: string) => void
  stop: () => void
  isSpeaking: boolean
  supported: boolean
  voices: VoiceOption[]
  selectedVoice: SpeechSynthesisVoice | null
  setSelectedVoice: (voice: SpeechSynthesisVoice) => void
  rate: number
  setRate: (rate: number) => void
  pitch: number
  setPitch: (pitch: number) => void
  isMuted: boolean
  setIsMuted: (muted: boolean) => void
  toggleMute: () => void
}

export default function useSpeechSynthesis(): UseSpeechSynthesisReturn {
  const [isSpeaking, setIsSpeaking] = useState(false)
  const [voices, setVoices] = useState<VoiceOption[]>([])
  const [selectedVoice, setSelectedVoice] = useState<SpeechSynthesisVoice | null>(null)
  const [rate, setRate] = useState<number>(1.0)
  const [pitch, setPitch] = useState<number>(1.0)
  const [isMuted, setIsMuted] = useState<boolean>(false)
  const utteranceRef = useRef<SpeechSynthesisUtterance | null>(null)

  const supported = typeof window !== 'undefined' && 'speechSynthesis' in window

  // Load external voices from browser speech engine
  useEffect(() => {
    if (!supported) return

    const loadVoices = () => {
      const available = window.speechSynthesis.getVoices()
      if (available && available.length > 0) {
        const mapped: VoiceOption[] = available.map((v) => ({
          voice: v,
          name: v.name,
          lang: v.lang,
          isDefault: v.default,
        }))
        setVoices(mapped)

        // Select a natural sounding English voice by default
        const preferred =
          available.find((v) => /natural|online|google|samantha|karen|daniel/i.test(v.name) && v.lang.startsWith('en')) ||
          available.find((v) => v.lang.startsWith('en')) ||
          available[0]

        if (preferred) {
          setSelectedVoice((current) => current || preferred)
        }
      }
    }

    loadVoices()
    if (window.speechSynthesis.onvoiceschanged !== undefined) {
      window.speechSynthesis.onvoiceschanged = loadVoices
    }
  }, [supported])

  const stop = useCallback(() => {
    if (!supported) return

    window.speechSynthesis.cancel()
    setIsSpeaking(false)
  }, [supported])

  const speak = useCallback(
    (text: string) => {
      if (!supported || !text || isMuted) return

      window.speechSynthesis.cancel()

      const utterance = new SpeechSynthesisUtterance(text)
      if (selectedVoice) {
        utterance.voice = selectedVoice
      }
      utterance.rate = rate
      utterance.pitch = pitch

      utterance.onstart = () => setIsSpeaking(true)
      utterance.onend = () => setIsSpeaking(false)
      utterance.onerror = () => setIsSpeaking(false)

      utteranceRef.current = utterance
      window.speechSynthesis.speak(utterance)
    },
    [supported, isMuted, selectedVoice, rate, pitch]
  )

  const toggleMute = useCallback(() => {
    setIsMuted((prev) => {
      if (!prev && supported) {
        window.speechSynthesis.cancel()
        setIsSpeaking(false)
      }
      return !prev
    })
  }, [supported])

  useEffect(() => {
    return () => {
      if (supported) {
        window.speechSynthesis.cancel()
      }
    }
  }, [supported])

  return {
    speak,
    stop,
    isSpeaking,
    supported,
    voices,
    selectedVoice,
    setSelectedVoice,
    rate,
    setRate,
    pitch,
    setPitch,
    isMuted,
    setIsMuted,
    toggleMute,
  }
}
