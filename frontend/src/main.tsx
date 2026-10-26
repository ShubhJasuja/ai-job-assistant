import { StrictMode } from 'react';
import { createRoot } from 'react-dom/client';
import App from './App';
import { MotionConfig } from 'motion/react';
createRoot(document.getElementById('root')!).render(<StrictMode><MotionConfig reducedMotion="user" transition={{duration:.25,ease:[.22,1,.36,1]}}><App /></MotionConfig></StrictMode>);
