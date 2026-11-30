/** @type {import('tailwindcss').Config} */
export default {
  content: ['./index.html', './src/**/*.{vue,js,ts,jsx,tsx}'],
  corePlugins: {
    preflight: false
  },
  theme: {
    extend: {
      colors: {
        brand: {
          DEFAULT: '#2A9D8F',
          hover: '#21867A',
          pressed: '#1A6E64',
          surface: '#EBF7F5'
        },
        apricot: {
          DEFAULT: '#F4A261',
          surface: '#FEF4EC'
        },
        canvas: '#FAF9F6',
        borderWarm: '#EFECE6'
      },
      borderRadius: {
        card: '16px'
      },
      boxShadow: {
        soft: '0 4px 20px rgba(31, 41, 55, 0.04)'
      }
    }
  },
  plugins: []
}
