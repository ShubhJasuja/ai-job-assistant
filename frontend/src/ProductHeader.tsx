import { motion, useReducedMotion } from 'motion/react';
import BrandIcon from './BrandIcon';

export const productRoutes = [
  ['Overview','Home'], ['Discover jobs','Discover Jobs'], ['Saved jobs','Saved Jobs'],
  ['Applications','Applications'], ['Resumes','Resume Studio'], ['Cover letters','Cover Letters'],
  ['Interview prep','Interview Prep'], ['Saved searches','Saved Searches'], ['Profile','Profile'], ['Settings','Settings'],
] as const;

function closeMenu(control: HTMLElement) {
  const menu = control.closest<HTMLDetailsElement>('details[open]');
  if (!menu) return false;
  menu.open = false;
  menu.querySelector('summary')?.focus();
  return true;
}

export default function ProductHeader({home=false, authenticated, name, navigate, signIn, signOut}: {
  home?:boolean;authenticated:boolean;name:string;navigate:(route:string)=>void;signIn:()=>void;signOut:()=>void;
}) {
  const reduced=useReducedMotion();
  return <motion.header className={`product-header ${home?'on-home':''}`} initial={reduced?false:{opacity:0,y:-6}} animate={{opacity:1,y:0}}
    onKeyDown={event=>{
      if (event.key==='Escape' && event.target instanceof HTMLElement && closeMenu(event.target)) event.preventDefault();
    }}>
    <a href="#Home" className="landing-brand" aria-label="Pathwise home" onClick={e=>{e.preventDefault();navigate('Overview');}}>
      <svg className="animated-brand" viewBox="0 0 32 32" aria-hidden="true"><motion.path d="M5 26 L26 5 M9 5 H26 V22" fill="none" stroke="currentColor" strokeWidth="2" initial={reduced?false:{pathLength:0}} animate={{pathLength:1}} transition={{duration:.55}} /></svg> Pathwise
    </a>
    <nav aria-label="Product navigation" className={home?'marketing-navigation':'compact-navigation'}>
      {home&&<><button onClick={()=>navigate('Overview')} aria-current="page">Home</button>
      <button onClick={()=>navigate('Discover jobs')}>Discover Jobs</button>
      <button onClick={()=>navigate('Resumes')}>Resume Studio</button></>}
      <details name="pathwise-header-menu" className="product-menu"><summary><BrandIcon name="Menu"/>{home?'More':'Menu'}</summary><div>{productRoutes.map(([route,label])=><button key={route} onClick={e=>{closeMenu(e.currentTarget);navigate(route);}}>{label}</button>)}</div></details>
    </nav>
    {authenticated?<details name="pathwise-header-menu" className="product-menu account-menu"><summary><BrandIcon name="Profile"/><span className="account-name">{name||'My account'}</span></summary><div><button onClick={e=>{closeMenu(e.currentTarget);navigate('Profile');}}>Profile</button><button onClick={e=>{closeMenu(e.currentTarget);navigate('Settings');}}>Settings</button><button onClick={e=>{closeMenu(e.currentTarget);signOut();}}>Sign out</button></div></details>:<button className="header-sign-in" onClick={signIn}>Sign in ↗</button>}
  </motion.header>;
}
