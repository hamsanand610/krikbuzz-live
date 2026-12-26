import { useEffect, useRef, useState } from 'react'

type RecognitionInstance = {
  lang: string
  interimResults: boolean
  continuous: boolean
  maxAlternatives: number
  onresult: ((e: { results: ArrayLike<ArrayLike<{ transcript: string }>> }) => void) | null
  onerror: ((e: { error: string }) => void) | null
  onend: (() => void) | null
  start: () => void
  stop: () => void
  abort: () => void
}

type RecognitionCtor = new () => RecognitionInstance

const MAX_LISTEN_MS = 15_000

export function getSpeechRecognitionCtor(win: unknown = typeof window !== 'undefined' ? window : undefined): RecognitionCtor | null {
  if (!win || typeof win !== 'object') return null
  const w = win as Record<string, unknown>
  const ctor = w.SpeechRecognition ?? w.webkitSpeechRecognition
  return typeof ctor === 'function' ? (ctor as RecognitionCtor) : null
}

export function formatForSpeech(text: string): string {
  // Pronounce cricket scores naturally (e.g. "176/8" -> "176 for 8").
  return text.replace(/\b(\d+)\/(\d+)\b/g, '$1 for $2')
}

export function mapSpeechError(code: string): string {
  switch (code) {
    case 'not-allowed':
    case 'service-not-allowed':
      return 'Microphone permission denied. You can still type your question.'
    case 'audio-capture':
      return 'No microphone detected.'
    case 'no-speech':
      return 'No speech detected. Try again or type your question.'
    case 'network':
      return 'Speech recognition network error.'
    case 'aborted':
      return ''
    default:
      return 'Voice input unavailable right now.'
  }
}

export function useVoiceAsk(onTranscript: (text: string) => void, offline: boolean) {
  const supported = getSpeechRecognitionCtor() !== null
  const ttsSupported = typeof window !== 'undefined' && 'speechSynthesis' in window
  const [listening, setListening] = useState(false)
  const [voiceError, setVoiceError] = useState('')
  const [speakingId, setSpeakingId] = useState<number | null>(null)
  const [lang, setLang] = useState<'en-IN' | 'ta-IN'>('en-IN')
  const recRef = useRef<RecognitionInstance | null>(null)
  const timerRef = useRef<number | null>(null)

  function clearTimer() {
    if (timerRef.current !== null) {
      window.clearTimeout(timerRef.current)
      timerRef.current = null
    }
  }

  function stopSpeaking() {
    if (!ttsSupported) return
    window.speechSynthesis.cancel()
    setSpeakingId(null)
  }

  function stopListening(abort = false) {
    clearTimer()
    const rec = recRef.current
    recRef.current = null
    if (rec) {
      try {
        if (abort) rec.abort()
        else rec.stop()
      } catch {
        /* ignore cleanup errors */
      }
    }
    setListening(false)
  }

  useEffect(() => {
    return () => {
      stopListening(true)
      stopSpeaking()
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [])

  useEffect(() => {
    if (offline && listening) stopListening(true)
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [offline])

  function startListening() {
    if (offline) {
      setVoiceError('Voice input requires an internet connection.')
      return
    }
    const Ctor = getSpeechRecognitionCtor()
    if (!Ctor) {
      setVoiceError('Voice input is not supported in this browser.')
      return
    }
    stopSpeaking()
    stopListening(true)
    setVoiceError('')
    try {
      const rec = new Ctor()
      rec.lang = lang
      rec.interimResults = true
      rec.continuous = false
      rec.maxAlternatives = 1
      rec.onresult = (e) => {
        let joined = ''
        for (let i = 0; i < e.results.length; i++) {
          joined += (e.results[i]?.[0]?.transcript ?? '') + ' '
        }
        const clean = joined.trim()
        if (clean) onTranscript(clean)
      }
      rec.onerror = (e) => {
        const msg = mapSpeechError(e.error)
        if (msg) setVoiceError(msg)
        stopListening(false)
      }
      rec.onend = () => {
        clearTimer()
        recRef.current = null
        setListening(false)
      }
      recRef.current = rec
      rec.start()
      setListening(true)
      timerRef.current = window.setTimeout(() => stopListening(false), MAX_LISTEN_MS)
    } catch {
      setVoiceError('Could not start microphone.')
      stopListening(true)
    }
  }

  function toggleSpeak(id: number, text: string) {
    if (!ttsSupported) return
    if (speakingId === id) {
      stopSpeaking()
      return
    }
    stopSpeaking()
    const utter = new SpeechSynthesisUtterance(formatForSpeech(text))
    utter.lang = 'en-IN'
    utter.rate = 1.0
    utter.onend = () => setSpeakingId(null)
    utter.onerror = () => setSpeakingId(null)
    setSpeakingId(id)
    window.speechSynthesis.speak(utter)
  }

  return {
    supported,
    ttsSupported,
    listening,
    voiceError,
    speakingId,
    lang,
    setLang,
    startListening,
    stopListening,
    toggleSpeak,
    stopSpeaking,
  }
}
