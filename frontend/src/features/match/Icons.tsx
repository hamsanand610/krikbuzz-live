export function Ball3D({ spinning = false, size = 16 }: { spinning?: boolean; size?: number }) {
  return (
    <svg
      className={'c-ball-3d' + (spinning ? ' spinning' : '')}
      width={size}
      height={size}
      viewBox="0 0 24 24"
      aria-hidden="true"
    >
      <defs>
        <radialGradient id="ballGrad" cx="35%" cy="30%" r="68%">
          <stop offset="0%" stopColor="#ffffff" />
          <stop offset="32%" stopColor="#d41514" />
          <stop offset="100%" stopColor="#4a0505" />
        </radialGradient>
      </defs>
      <circle cx="12" cy="12" r="10" fill="url(#ballGrad)" stroke="#cbcbca" strokeWidth="1.2" />
      <path
        d="M7.5 4.8c3.6 4.5 3.6 9.9 0 14.4M16.5 4.8c-3.6 4.5-3.6 9.9 0 14.4"
        stroke="#f7f7f7"
        strokeWidth="1.35"
        strokeDasharray="2 1.5"
        fill="none"
      />
    </svg>
  )
}

export function Bat3D({ size = 18 }: { size?: number }) {
  return (
    <svg className="bat-3d" width={size} height={size} viewBox="0 0 24 24" aria-hidden="true">
      <defs>
        <linearGradient id="bladeGrad" x1="0" y1="0" x2="1" y2="1">
          <stop offset="0%" stopColor="#f5f5f5" />
          <stop offset="55%" stopColor="#cbcbca" />
          <stop offset="100%" stopColor="#6c6c70" />
        </linearGradient>
      </defs>
      <path
        d="M16.2 3.2l4.6 4.6-8.9 9.8c-.6.6-1.5.7-2.2.2l-2.3-2.3c-.5-.7-.4-1.6.2-2.2l8.6-10.1z"
        fill="url(#bladeGrad)"
        stroke="#080808"
        strokeWidth="1.1"
      />
      <path d="M11 13.5l5.4-6.2" stroke="#ffffff" strokeWidth="1.1" opacity="0.7" />
      <path
        d="M7.6 16.4l-3.8 3.8"
        stroke="#d41514"
        strokeWidth="2.8"
        strokeLinecap="round"
      />
    </svg>
  )
}

export function Stumps3D({ size = 18 }: { size?: number }) {
  return (
    <svg className="stumps-3d" width={size} height={size} viewBox="0 0 24 24" aria-hidden="true">
      <defs>
        <linearGradient id="stumpGrad" x1="0" y1="0" x2="1" y2="0">
          <stop offset="0%" stopColor="#ffffff" />
          <stop offset="60%" stopColor="#cbcbca" />
          <stop offset="100%" stopColor="#6e6e72" />
        </linearGradient>
      </defs>
      <rect x="6" y="7" width="2.2" height="14" rx="1" fill="url(#stumpGrad)" />
      <rect x="10.9" y="7" width="2.2" height="14" rx="1" fill="url(#stumpGrad)" />
      <rect x="15.8" y="8" width="2.2" height="13" rx="1" fill="url(#stumpGrad)" transform="rotate(8 16.9 14)" />
      <path className="bail-left" d="M5.5 5.2l4.2-1.2" stroke="#d41514" strokeWidth="2.2" strokeLinecap="round" />
      <path className="bail-right" d="M14.2 3.8l4.4 1.6" stroke="#d41514" strokeWidth="2.2" strokeLinecap="round" />
    </svg>
  )
}

export function WhiteBall3D({ size = 14 }: { size?: number }) {
  return (
    <svg className="c-ball-3d" width={size} height={size} viewBox="0 0 24 24" aria-hidden="true">
      <defs>
        <radialGradient id="whiteBallLegendGrad" cx="35%" cy="30%" r="68%">
          <stop offset="0%" stopColor="#ffffff" />
          <stop offset="65%" stopColor="#dededc" />
          <stop offset="100%" stopColor="#8c8c90" />
        </radialGradient>
      </defs>
      <circle cx="12" cy="12" r="10" fill="url(#whiteBallLegendGrad)" stroke="#cbcbca" strokeWidth="1" />
      <path
        d="M7.5 4.8c3.6 4.5 3.6 9.9 0 14.4M16.5 4.8c-3.6 4.5-3.6 9.9 0 14.4"
        stroke="#d41514"
        strokeWidth="1.5"
        strokeDasharray="2 1.4"
        fill="none"
      />
    </svg>
  )
}
