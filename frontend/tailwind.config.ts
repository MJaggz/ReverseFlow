import type { Config } from 'tailwindcss';

export default {
  content: ['./index.html', './src/**/*.{ts,tsx}'],
  theme: {
    extend: {
      colors: { forest: '#173f35', coral: '#e28052', paper: '#f4f7f5' },
      fontFamily: { sans: ['Manrope', 'ui-sans-serif', 'system-ui'], mono: ['DM Mono', 'monospace'] },
    },
  },
} satisfies Config;
