export type PreparedForm={status:string;message:string;fields:{step:number;name:string;label:string;type:string;required:boolean;value:string;choices:{value:string;label:string}[];filled:boolean;answerKey:string|null}[];missing:string[];schemaHash:string|null;destination:string|null;steps:number};
export default function ApplicationFormReport({report}:{report:PreparedForm}){
  return <section className="actual-form-report" aria-label="Actual employer form results"><h3>Actual form results</h3><p>{report.message}</p><p>{report.steps} inspected {report.steps===1?'page':'pages'}. These are values observed in the isolated browser, not an interactive employer session.</p>
    {report.missing.length>0&&<div role="alert" className="workspace-alert error"><strong>Needs your attention</strong><ul>{report.missing.map((value,i)=><li key={i}>{value}</li>)}</ul></div>}
    <dl>{report.fields.map((field,i)=><div className="actual-form-field" key={`${field.step}-${field.name}-${i}`}><dt>{field.label}{field.required?' · required':''}<small>Page {field.step} · {field.type}</small></dt><dd><span>{field.filled?'Checked in form':'Needs input'}</span><pre>{field.value||'Not supplied'}</pre>{field.choices.length>0&&<small>Available values: {field.choices.map(c=>`${c.label} (${c.value})`).join(' · ')}</small>}</dd></div>)}</dl>
  </section>;
}
