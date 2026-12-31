import {ReactNode,useId,useState} from 'react';
import BrandIcon from './BrandIcon';

/** Explicit text action, with mounted content so expanding never discards form state. */
export default function Disclosure({title,children,className=''}:{title:string;children:ReactNode;className?:string}) {
  const [open,setOpen]=useState(false);
  const id=useId();
  return <section className={`disclosure ${className}`}>
    <button type="button" className="disclosure-toggle" aria-expanded={open} aria-controls={id} onClick={()=>setOpen(!open)}>
      <span>{title}</span><span className="disclosure-action" aria-hidden="true"><BrandIcon name={open?'ChevronUp':'ChevronDown'}/></span>
    </button>
    <div id={id} className="disclosure-content" hidden={!open}>{children}</div>
  </section>;
}
