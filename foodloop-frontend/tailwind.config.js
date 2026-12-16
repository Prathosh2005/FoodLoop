/** @type {import('tailwindcss').Config} */
export default {
  content: ['./index.html', './src/**/*.{js,jsx}'],
  theme: {
    extend: {
      colors: {
        brand: {
          50: '#f1f8f4',
          100: '#dceee3',
          200: '#bbddc8',
          300: '#8cc4a4',
          400: '#58a37c',
          500: '#35845d',
          600: '#246848',
          700: '#1c533a',
          800: '#18422f',
          900: '#143728',
          950: '#0a1f16',
        },
        surface: {
          warm: '#faf9f5',
          sand: '#f3f1ea',
          border: '#e4e2d8',
        },
      },
      fontFamily: {
        sans: [
          'Inter',
          'system-ui',
          '-apple-system',
          'BlinkMacSystemFont',
          '"Segoe UI"',
          'Roboto',
          'sans-serif',
        ],
      },
      boxShadow: {
        card: '0 1px 3px 0 rgba(16, 40, 28, 0.06), 0 1px 2px -1px rgba(16, 40, 28, 0.04)',
        elevated: '0 8px 24px -6px rgba(16, 40, 28, 0.08), 0 2px 6px -2px rgba(16, 40, 28, 0.04)',
      },
    },
  },
  plugins: [],
};
