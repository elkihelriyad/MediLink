import type { Config } from 'tailwindcss';

export default {
  content: ['./index.html', './src/**/*.{ts,tsx}'],
  theme: {
    extend: {
      colors: {
        night: 'var(--color-night)',
        ink: 'var(--color-ink)',
        muted: 'var(--color-ink-muted)',
        cobalt: 'var(--color-accent)',
        deep: 'var(--color-accent-deep)',
        mist: 'var(--color-paper-mist)',
        paper: 'var(--color-paper)',
        rule: 'var(--color-rule)',
        'status-ok': 'var(--color-status-ok)',
        'status-ok-bg': 'var(--color-status-ok-bg)',
        'status-warn': 'var(--color-status-warn)',
        'status-warn-bg': 'var(--color-status-warn-bg)',
        'status-danger': 'var(--color-status-danger)',
        'status-danger-bg': 'var(--color-status-danger-bg)',
      },
      fontFamily: {
        display: ['var(--font-display)'],
        body: ['var(--font-body)'],
        mono: ['var(--font-mono)'],
      },
      borderRadius: {
        card: 'var(--radius-card)',
        control: 'var(--radius-control)',
      },
      boxShadow: {
        elevated: 'var(--shadow-elevated)',
      },
    },
  },
  plugins: [],
} satisfies Config;
