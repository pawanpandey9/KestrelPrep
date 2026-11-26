import { useRef, useMemo, useState, useEffect } from 'react'
import { Canvas, useFrame } from '@react-three/fiber'
import * as THREE from 'three'

interface InterviewerAvatar3DProps {
  isSpeaking: boolean
  isListening?: boolean
  isLoading?: boolean
  isCopyDetected?: boolean
  copyAlertMessage?: string
  interviewerName?: string
  interviewerRole?: string
  onToggleMute?: () => void
  isMuted?: boolean
}

// -------------------------------------------------------------
// 3D Avatar Robot Head & Bust Component
// -------------------------------------------------------------
function AvatarBust({
  isSpeaking,
  isListening,
  isLoading,
  isCopyDetected = false,
}: {
  isSpeaking: boolean
  isListening: boolean
  isLoading: boolean
  isCopyDetected?: boolean
}) {
  const headGroupRef = useRef<THREE.Group>(null)
  const mouthRef = useRef<THREE.Mesh>(null)
  const leftEyeRef = useRef<THREE.Mesh>(null)
  const rightEyeRef = useRef<THREE.Mesh>(null)
  const haloRingRef = useRef<THREE.Mesh>(null)
  const antennaLightRef = useRef<THREE.PointLight>(null)

  // Blinking state
  const [blinkProgress, setBlinkProgress] = useState(1)
  const blinkTimerRef = useRef(0)

  // Mouse tracking state
  const targetLook = useRef({ x: 0, y: 0 })

  useEffect(() => {
    const handleMouseMove = (e: MouseEvent) => {
      const x = (e.clientX / window.innerWidth) * 2 - 1
      const y = -(e.clientY / window.innerHeight) * 2 + 1
      targetLook.current = { x: x * 0.25, y: y * 0.15 }
    }
    window.addEventListener('mousemove', handleMouseMove)
    return () => window.removeEventListener('mousemove', handleMouseMove)
  }, [])

  // Animation frame loop
  useFrame((state, delta) => {
    const t = state.clock.getElapsedTime()

    // Idle breathing & floating
    if (headGroupRef.current) {
      const idleFloat = Math.sin(t * 1.5) * 0.05
      const idleTilt = Math.sin(t * 0.8) * 0.02

      // Smooth gaze towards mouse target (or slight shake on copy alert)
      const shakeX = isCopyDetected ? Math.sin(t * 30) * 0.04 : 0
      headGroupRef.current.position.y = idleFloat
      headGroupRef.current.rotation.y = THREE.MathUtils.lerp(
        headGroupRef.current.rotation.y,
        targetLook.current.x + shakeX + (isSpeaking ? Math.sin(t * 6) * 0.03 : 0),
        0.05
      )
      headGroupRef.current.rotation.x = THREE.MathUtils.lerp(
        headGroupRef.current.rotation.x,
        targetLook.current.y + idleTilt + (isSpeaking ? Math.cos(t * 5) * 0.02 : 0),
        0.05
      )
    }

    // Mouth animation when speaking or alert
    if (mouthRef.current) {
      if (isCopyDetected) {
        // Firm stern mouth shape
        mouthRef.current.scale.set(1.2, 0.2, 1)
      } else if (isSpeaking) {
        // Multi-frequency wave for natural speech cadence
        const speechScaleY = 1 + Math.abs(Math.sin(t * 14)) * 1.8 + Math.abs(Math.sin(t * 22)) * 1.2
        const speechScaleX = 1 + Math.sin(t * 10) * 0.3
        mouthRef.current.scale.set(speechScaleX, speechScaleY, 1)
      } else if (isListening) {
        // Subtle listening pulse
        const pulse = 1 + Math.sin(t * 4) * 0.2
        mouthRef.current.scale.set(pulse, 0.4, 1)
      } else {
        // Neutral closed mouth
        mouthRef.current.scale.lerp(new THREE.Vector3(1, 0.3, 1), 0.1)
      }
    }

    // Periodic natural blinking
    blinkTimerRef.current += delta
    if (blinkTimerRef.current > 3.5 + Math.sin(t) * 1.5) {
      blinkTimerRef.current = 0
      setBlinkProgress(0.1)
    }

    // Recover from blink
    if (leftEyeRef.current && rightEyeRef.current) {
      const currentScaleY = leftEyeRef.current.scale.y
      const targetScaleY = blinkProgress < 0.9 ? 0.1 : 1
      const nextScaleY = THREE.MathUtils.lerp(currentScaleY, targetScaleY, 0.2)
      leftEyeRef.current.scale.y = nextScaleY
      rightEyeRef.current.scale.y = nextScaleY
      if (Math.abs(nextScaleY - 1) < 0.05) {
        setBlinkProgress(1)
      }
    }

    // Halo ring orbit (spins rapidly during proctor alert)
    if (haloRingRef.current) {
      const spinSpeed = isCopyDetected ? 4.0 : isLoading ? 2.5 : 0.6
      haloRingRef.current.rotation.z += delta * spinSpeed
      haloRingRef.current.rotation.x = Math.sin(t * 0.7) * 0.3
    }

    // Antenna LED pulsing / strobe
    if (antennaLightRef.current) {
      if (isCopyDetected) {
        antennaLightRef.current.intensity = 3.5 + Math.sin(t * 20) * 1.5
      } else if (isSpeaking) {
        antennaLightRef.current.intensity = 2.5 + Math.sin(t * 12) * 1.2
      } else if (isListening) {
        antennaLightRef.current.intensity = 2.0 + Math.sin(t * 6) * 0.8
      } else {
        antennaLightRef.current.intensity = 1.2 + Math.sin(t * 2) * 0.4
      }
    }
  })

  // Theme materials
  const chassisMat = useMemo(
    () =>
      new THREE.MeshStandardMaterial({
        color: '#1e293b',
        metalness: 0.85,
        roughness: 0.2,
      }),
    []
  )

  const facePlateMat = useMemo(
    () =>
      new THREE.MeshStandardMaterial({
        color: '#0f172a',
        metalness: 0.9,
        roughness: 0.1,
      }),
    []
  )

  const glowColor = isCopyDetected
    ? '#ef4444' // Crimson warning red on cheat/copy detection
    : isSpeaking
    ? '#60a5fa'
    : isListening
    ? '#34d399'
    : isLoading
    ? '#fbbf24'
    : '#818cf8'

  const visorGlowMat = useMemo(
    () =>
      new THREE.MeshStandardMaterial({
        color: glowColor,
        emissive: glowColor,
        emissiveIntensity: isCopyDetected ? 1.6 : 0.9,
        roughness: 0.3,
      }),
    [glowColor, isCopyDetected]
  )

  const eyeMat = useMemo(
    () =>
      new THREE.MeshStandardMaterial({
        color: isCopyDetected ? '#ff6b6b' : '#ffffff',
        emissive: glowColor,
        emissiveIntensity: isCopyDetected ? 2.2 : 1.5,
      }),
    [glowColor, isCopyDetected]
  )

  const accentGold = useMemo(
    () =>
      new THREE.MeshStandardMaterial({
        color: isCopyDetected ? '#f87171' : '#38bdf8',
        metalness: 0.95,
        roughness: 0.15,
      }),
    [isCopyDetected]
  )

  return (
    <group ref={headGroupRef} position={[0, -0.1, 0]}>
      {/* Dynamic Lighting */}
      <pointLight
        ref={antennaLightRef}
        position={[0, 1.8, 0.4]}
        color={glowColor}
        distance={4}
        intensity={2.0}
      />

      {/* Halo Orbiting Ring */}
      <mesh ref={haloRingRef} position={[0, 0.5, 0]}>
        <torusGeometry args={[1.25, 0.018, 16, 64]} />
        <meshStandardMaterial
          color={glowColor}
          emissive={glowColor}
          emissiveIntensity={isCopyDetected ? 1.8 : 1.2}
          wireframe={false}
          transparent
          opacity={0.75}
        />
      </mesh>

      {/* Head Outer Shell */}
      <mesh material={chassisMat} position={[0, 0.5, 0]} castShadow>
        <sphereGeometry args={[0.72, 32, 32]} />
      </mesh>

      {/* Sleek Dark Visor / Face Screen */}
      <mesh material={facePlateMat} position={[0, 0.48, 0.36]} scale={[0.88, 0.72, 0.55]}>
        <sphereGeometry args={[0.55, 32, 32]} />
      </mesh>

      {/* Expressive Visor Eyes */}
      <group position={[0, 0.58, 0.62]}>
        {/* Left Eye */}
        <mesh ref={leftEyeRef} material={eyeMat} position={[-0.22, 0, 0]}>
          <capsuleGeometry args={[0.045, 0.08, 16, 16]} />
        </mesh>
        {/* Right Eye */}
        <mesh ref={rightEyeRef} material={eyeMat} position={[0.22, 0, 0]}>
          <capsuleGeometry args={[0.045, 0.08, 16, 16]} />
        </mesh>
      </group>

      {/* Reactive Mouth / Audio Waveform Bar */}
      <mesh ref={mouthRef} material={visorGlowMat} position={[0, 0.32, 0.62]}>
        <boxGeometry args={[0.22, 0.035, 0.02]} />
      </mesh>

      {/* Futuristic Headset / Ear Sensors */}
      <group position={[0, 0.5, 0]}>
        {/* Left Earpiece */}
        <mesh material={accentGold} position={[-0.73, 0, 0]} rotation={[0, 0, Math.PI / 2]}>
          <cylinderGeometry args={[0.18, 0.18, 0.08, 32]} />
        </mesh>
        <mesh position={[-0.78, 0, 0]} rotation={[0, 0, Math.PI / 2]}>
          <ringGeometry args={[0.08, 0.14, 24]} />
          <meshStandardMaterial color={glowColor} emissive={glowColor} emissiveIntensity={1.2} />
        </mesh>

        {/* Right Earpiece */}
        <mesh material={accentGold} position={[0.73, 0, 0]} rotation={[0, 0, Math.PI / 2]}>
          <cylinderGeometry args={[0.18, 0.18, 0.08, 32]} />
        </mesh>
        <mesh position={[0.78, 0, 0]} rotation={[0, 0, Math.PI / 2]}>
          <ringGeometry args={[0.08, 0.14, 24]} />
          <meshStandardMaterial color={glowColor} emissive={glowColor} emissiveIntensity={1.2} />
        </mesh>

        {/* Headband Arch */}
        <mesh material={chassisMat} position={[0, 0.68, 0]} rotation={[Math.PI / 2, 0, 0]}>
          <torusGeometry args={[0.74, 0.04, 16, 48, Math.PI]} />
        </mesh>
      </group>

      {/* Cyber Neck with Ring Joints */}
      <mesh material={chassisMat} position={[0, -0.22, 0]}>
        <cylinderGeometry args={[0.22, 0.26, 0.35, 32]} />
      </mesh>
      <mesh material={accentGold} position={[0, -0.2, 0]}>
        <torusGeometry args={[0.25, 0.025, 16, 32]} />
      </mesh>

      {/* Futuristic Collar / Shoulder Bust */}
      <mesh material={chassisMat} position={[0, -0.65, 0]} scale={[1.2, 0.5, 0.7]}>
        <sphereGeometry args={[0.8, 32, 32, 0, Math.PI * 2, 0, Math.PI * 0.5]} />
      </mesh>

      {/* Chest Core / Glowing Status Node */}
      <mesh position={[0, -0.5, 0.42]}>
        <cylinderGeometry args={[0.1, 0.1, 0.04, 32]} />
        <meshStandardMaterial
          color={glowColor}
          emissive={glowColor}
          emissiveIntensity={isCopyDetected ? 2.5 : 1.6}
        />
      </mesh>
    </group>
  )
}

// -------------------------------------------------------------
// Main Exported InterviewerAvatar3D Component
// -------------------------------------------------------------
export default function InterviewerAvatar3D({
  isSpeaking,
  isListening = false,
  isLoading = false,
  isCopyDetected = false,
  copyAlertMessage,
  interviewerName = 'Aria (AI Interviewer)',
  interviewerRole = 'Senior Tech Interviewer',
  onToggleMute,
  isMuted = false,
}: InterviewerAvatar3DProps) {
  return (
    <div className={`relative overflow-hidden rounded-3xl border transition-all duration-300 shadow-xl ${
      isCopyDetected
        ? 'border-red-500/80 bg-linear-to-b from-red-950 via-slate-950 to-red-950 ring-2 ring-red-500/50'
        : 'border-slate-200 bg-linear-to-b from-slate-900 via-slate-950 to-slate-900 dark:border-slate-800'
    }`}>
      {/* 3D WebGL Canvas */}
      <div className="h-64 w-full cursor-grab active:cursor-grabbing sm:h-72">
        <Canvas
          camera={{ position: [0, 0.4, 2.8], fov: 42 }}
          gl={{ antialias: true, alpha: true }}
        >
          <ambientLight intensity={0.7} />
          <directionalLight position={[3, 4, 3]} intensity={1.2} />
          <directionalLight
            position={[-3, 2, -2]}
            intensity={0.5}
            color={isCopyDetected ? '#ef4444' : '#818cf8'}
          />
          <AvatarBust
            isSpeaking={isSpeaking && !isMuted}
            isListening={isListening}
            isLoading={isLoading}
            isCopyDetected={isCopyDetected}
          />
        </Canvas>
      </div>

      {/* Top HUD Badges */}
      <div className="pointer-events-none absolute top-3 left-3 right-3 flex items-center justify-between">
        <div className={`flex items-center gap-2 rounded-full border px-3 py-1 backdrop-blur-md transition-all ${
          isCopyDetected
            ? 'border-red-500/80 bg-red-950/90 text-red-200 animate-pulse'
            : 'border-slate-700/60 bg-slate-900/80 text-slate-200'
        }`}>
          <span
            className={`h-2.5 w-2.5 rounded-full ${
              isCopyDetected
                ? 'animate-ping bg-red-500'
                : isSpeaking && !isMuted
                ? 'animate-ping bg-blue-400'
                : isListening
                ? 'animate-pulse bg-emerald-400'
                : isLoading
                ? 'animate-bounce bg-amber-400'
                : 'bg-slate-400'
            }`}
          />
          <span className="text-[11px] font-semibold tracking-wider uppercase">
            {isCopyDetected
              ? '🚨 Copy/Paste Detected!'
              : isLoading
              ? 'Analyzing'
              : isSpeaking && !isMuted
              ? 'Speaking'
              : isListening
              ? 'Listening'
              : 'Active'}
          </span>
        </div>

        {onToggleMute && (
          <button
            type="button"
            onClick={onToggleMute}
            className="pointer-events-auto flex h-8 w-8 items-center justify-center rounded-full border border-slate-700/60 bg-slate-900/80 text-sm text-slate-200 shadow-sm backdrop-blur-md transition hover:bg-slate-800"
            title={isMuted ? 'Unmute AI Voice' : 'Mute AI Voice'}
          >
            {isMuted ? '🔇' : '🔊'}
          </button>
        )}
      </div>

      {/* Real-time Copy Warning Banner */}
      {isCopyDetected && (
        <div className="pointer-events-none absolute inset-x-3 bottom-14 z-20 rounded-xl border border-red-500/80 bg-red-950/95 p-2.5 shadow-xl backdrop-blur-md transition-all animate-bounce">
          <div className="flex items-center gap-2">
            <span className="text-base">⚠️</span>
            <div className="min-w-0 flex-1">
              <p className="text-xs font-bold text-red-200">
                AI Proctor Alert: External Copy Detected
              </p>
              <p className="text-[10px] text-red-300 truncate">
                {copyAlertMessage || 'Formulate original answers in your own words.'}
              </p>
            </div>
          </div>
        </div>
      )}

      {/* Bottom Info Bar */}
      <div className="border-t border-slate-800/80 bg-slate-950/90 px-4 py-3 backdrop-blur-md">
        <div className="flex items-center justify-between">
          <div>
            <h3 className="text-sm font-bold text-white flex items-center gap-1.5">
              <span>{interviewerName}</span>
              <span className={`rounded px-1.5 py-0.5 text-[10px] font-medium ${
                isCopyDetected
                  ? 'bg-red-500/30 text-red-300'
                  : 'bg-blue-500/20 text-blue-300'
              }`}>
                {isCopyDetected ? 'Proctor Mode' : '3D Avatar'}
              </span>
            </h3>
            <p className="text-xs text-slate-400">{interviewerRole}</p>
          </div>

          <div className="flex items-center gap-1 text-[11px] text-slate-400 font-mono">
            <span className={`inline-block h-1.5 w-1.5 rounded-full ${
              isCopyDetected ? 'bg-red-500 animate-ping' : 'bg-emerald-400 animate-pulse'
            }`} />
            <span>{isCopyDetected ? 'Alert: Flagged' : 'Voice: External'}</span>
          </div>
        </div>
      </div>
    </div>
  )
}
