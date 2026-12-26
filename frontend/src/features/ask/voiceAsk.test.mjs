import assert from 'node:assert/strict'
import test from 'node:test'
import { formatForSpeech, getSpeechRecognitionCtor, mapSpeechError } from './useVoiceAsk.ts'

test('detects SpeechRecognition and webkitSpeechRecognition safely', () => {
  assert.equal(getSpeechRecognitionCtor({}), null)
  assert.equal(getSpeechRecognitionCtor(undefined), null)
  function MockRec() {}
  assert.equal(getSpeechRecognitionCtor({ SpeechRecognition: MockRec }), MockRec)
  assert.equal(getSpeechRecognitionCtor({ webkitSpeechRecognition: MockRec }), MockRec)
})

test('formats cricket scores naturally for speech synthesis', () => {
  assert.equal(formatForSpeech('Coral Reef Comets are 176/8 in 20.0 overs.'), 'Coral Reef Comets are 176 for 8 in 20.0 overs.')
  assert.equal(formatForSpeech('Zane Reed took 3/24.'), 'Zane Reed took 3 for 24.')
})

test('maps speech recognition errors to clear user messages', () => {
  assert.match(mapSpeechError('not-allowed'), /denied/i)
  assert.match(mapSpeechError('audio-capture'), /no microphone/i)
  assert.match(mapSpeechError('no-speech'), /no speech/i)
  assert.match(mapSpeechError('network'), /network/i)
  assert.equal(mapSpeechError('aborted'), '')
})
