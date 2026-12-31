import {useId} from 'react';
import BrandIcon from './BrandIcon';

type Choice = {value:string;label:string;hint?:string;disabled?:boolean};

/** Native radios retain arrow-key navigation, form semantics and disabled behavior. */
export default function ChoiceField({label,value,options,onChange,ariaLabel,className=''}:{
  label:string;value:string;options:Choice[];onChange:(value:string)=>void;ariaLabel?:string;className?:string;
}){
  const name=useId();
  return <fieldset className={`choice-field ${className}`} aria-label={ariaLabel||label}>
    <legend>{label}</legend>
    <div className="choice-options">{options.map(option=><label className="choice-option" key={option.value}>
      <input type="radio" name={name} value={option.value} checked={value===option.value} disabled={option.disabled} onChange={()=>onChange(option.value)}/>
      <span><strong><span>{option.label}</span><span className="choice-check" aria-hidden="true"><BrandIcon name="Check"/></span></strong>{option.hint&&<small>{option.hint}</small>}</span>
    </label>)}</div>
  </fieldset>;
}
