import React from 'react';
import ReactDOM from 'react-dom/client';
import { CssBaseline, ThemeProvider } from '@mui/material';
import { useEffect, useMemo, useState } from 'react';
import App from './App';
import { createResearchMindTheme } from './theme/theme';

function Root() {
  const [mode, setMode] = useState<'light' | 'dark'>(() => {
    const savedMode = window.localStorage.getItem('researchmind-theme');
    return savedMode === 'dark' ? 'dark' : 'light';
  });

  useEffect(() => {
    window.localStorage.setItem('researchmind-theme', mode);
  }, [mode]);

  const theme = useMemo(() => createResearchMindTheme(mode), [mode]);

  return (
    <ThemeProvider theme={theme}>
      <CssBaseline />
      <App mode={mode} onToggleMode={() => setMode((current) => (current === 'light' ? 'dark' : 'light'))} />
    </ThemeProvider>
  );
}

ReactDOM.createRoot(document.getElementById('root')!).render(
  <React.StrictMode>
    <Root />
  </React.StrictMode>
);
