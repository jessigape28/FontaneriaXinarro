import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import { BrowserRouter } from 'react-router-dom';
import './index.css'
import App from './App.jsx'
import { applyTheme, useThemeStore, watchSystemTheme } from './store/themeStore';

// Por si el script de index.html no pudo aplicar el tema, se asegura aquí también.
applyTheme(useThemeStore.getState().mode);
watchSystemTheme();

createRoot(document.getElementById('root')).render(
  <StrictMode>
    <BrowserRouter>
      <App />
    </BrowserRouter>
  </StrictMode>,
)
