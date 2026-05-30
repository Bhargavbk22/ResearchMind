import { createTheme } from '@mui/material/styles';

export function createResearchMindTheme(mode: 'light' | 'dark') {
  const isDark = mode === 'dark';

  return createTheme({
    palette: {
      mode,
      primary: {
        main: '#315f72'
      },
      secondary: {
        main: '#7a4d7e'
      },
      success: {
        main: '#3f7d57'
      },
      warning: {
        main: '#b86b2e'
      },
      background: {
        default: isDark ? '#11161a' : '#f7f8f6',
        paper: isDark ? '#182026' : '#ffffff'
      },
      text: {
        primary: isDark ? '#eef2f5' : '#20252a',
        secondary: isDark ? '#b1bcc4' : '#5a6470'
      }
    },
    shape: {
      borderRadius: 8
    },
    typography: {
      fontFamily: ['Inter', 'Segoe UI', 'Arial', 'sans-serif'].join(','),
      h1: {
        fontSize: '2rem',
        fontWeight: 760,
        letterSpacing: 0
      },
      h2: {
        fontSize: '1.45rem',
        fontWeight: 720,
        letterSpacing: 0
      },
      h3: {
        fontSize: '1rem',
        fontWeight: 700,
        letterSpacing: 0
      },
      button: {
        textTransform: 'none',
        fontWeight: 700,
        letterSpacing: 0
      }
    },
    components: {
      MuiCard: {
        styleOverrides: {
          root: {
            border: isDark ? '1px solid #2b3942' : '1px solid #e0e5e4',
            boxShadow: isDark ? '0 10px 28px rgba(0, 0, 0, 0.28)' : '0 8px 24px rgba(20, 31, 43, 0.06)'
          }
        }
      }
    }
  });
}
