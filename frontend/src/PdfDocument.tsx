import {useEffect,useRef,useState} from 'react';
import {getDocument,GlobalWorkerOptions,PDFDocumentLoadingTask,PDFDocumentProxy,RenderTask} from 'pdfjs-dist';
import workerUrl from 'pdfjs-dist/build/pdf.worker.min.mjs?url';
import './pdf-document.css';

GlobalWorkerOptions.workerSrc=workerUrl;

/** Render saved PDF bytes, never a reconstruction of the resume's text or HTML. */
export default function PdfDocument({file,title}:{file:Blob;title:string}){
  const [document,setDocument]=useState<PDFDocumentProxy|null>(null);const [page,setPage]=useState(1);const [zoom,setZoom]=useState('FIT');
  const [width,setWidth]=useState(400);const [error,setError]=useState('');const [rendered,setRendered]=useState(false);const [text,setText]=useState('');
  const [drawnPage,setDrawnPage]=useState(0);
  const frame=useRef<HTMLDivElement>(null),canvas=useRef<HTMLCanvasElement>(null),render=useRef<RenderTask|null>(null);
  useEffect(()=>{
    const element=frame.current;if(!element)return;
    const observer=new ResizeObserver(entries=>setWidth(Math.max(160,Math.floor(entries[0].contentRect.width)-32)));
    observer.observe(element);return()=>observer.disconnect();
  },[]);
  useEffect(()=>{
    let active=true;let task:PDFDocumentLoadingTask|undefined;
    setDocument(null);setPage(1);setError('');setRendered(false);setText('');
    void file.arrayBuffer().then(async bytes=>{
      if(!active)return;
      task=getDocument({data:new Uint8Array(bytes),useWasm:false,useSystemFonts:false,
        standardFontDataUrl:'/pdfjs/standard_fonts/',cMapUrl:'/pdfjs/cmaps/',cMapPacked:true,useWorkerFetch:true});
      const loaded=await task.promise;if(active)setDocument(loaded);
    }).catch(()=>{if(active)setError('The saved PDF could not be displayed. You can still download it and open it in a PDF reader.');});
    return()=>{active=false;render.current?.cancel();if(task)void task.destroy().catch(()=>undefined);};
  },[file]);
  useEffect(()=>{
    if(!document)return;
    let active=true;let current:RenderTask|undefined;setRendered(false);setError('');
    void(async()=>{
      const previous=render.current;if(previous){previous.cancel();await previous.promise.catch(()=>undefined);}
      const pdfPage=await document.getPage(page);if(!active||!canvas.current)return;
      const natural=pdfPage.getViewport({scale:1});const requested=zoom==='FIT'?Math.min(width/natural.width,2):Number(zoom);
      const ratio=Math.min(window.devicePixelRatio||1,2);
      if(!Number.isFinite(natural.width*natural.height)||natural.width<=0||natural.height<=0)throw new Error('Invalid page dimensions');
      const scale=Math.min(requested,5000/(Math.max(natural.width,natural.height)*ratio),Math.sqrt(8_000_000/(natural.width*natural.height))/ratio);
      const viewport=pdfPage.getViewport({scale});const surface=canvas.current;
      surface.width=Math.ceil(viewport.width*ratio);surface.height=Math.ceil(viewport.height*ratio);surface.style.width=`${viewport.width}px`;surface.style.height=`${viewport.height}px`;
      const context=surface.getContext('2d');if(!context)throw new Error('Canvas is unavailable');
      current=pdfPage.render({canvas:surface,canvasContext:context,viewport,transform:ratio===1?undefined:[ratio,0,0,ratio,0,0]});render.current=current;
      await current.promise;const content=await pdfPage.getTextContent();
      if(active){setText(content.items.map(item=>'str'in item?item.str+('hasEOL'in item&&item.hasEOL?'\n':' '):'').join(''));setDrawnPage(page);setRendered(true);}
    })().catch(failure=>{if(active&&failure?.name!=='RenderingCancelledException')setError('This page could not be rendered. Download the PDF to inspect it in your reader.');});
    return()=>{active=false;current?.cancel();};
  },[document,page,width,zoom]);
  return <section className="pdf-document" aria-label={title} data-pdf-rendered={rendered?'true':'false'} data-pdf-page={rendered?drawnPage:0}>
    <div className="pdf-document-toolbar"><div><button type="button" aria-label="Previous PDF page" disabled={!document||page<=1} onClick={()=>setPage(value=>value-1)}>←</button><span aria-live="polite">Page {page} of {document?.numPages||'…'}</span><button type="button" aria-label="Next PDF page" disabled={!document||page>=document.numPages} onClick={()=>setPage(value=>value+1)}>→</button></div><label>Zoom<select aria-label="PDF zoom" value={zoom} onChange={event=>setZoom(event.target.value)}><option value="FIT">Fit width</option>{[.75,1,1.25,1.5,2].map(value=><option key={value} value={value}>{value*100}%</option>)}</select></label></div>
    {!rendered&&!error&&<p className="pdf-document-status" role="status">{document?'Rendering saved page…':'Loading saved PDF…'}</p>}
    {error&&<p className="pdf-document-error" role="alert">{error}</p>}
    <div className="pdf-document-frame" ref={frame}><canvas ref={canvas} role="img" aria-label={`Rendered PDF page ${page}`} style={{visibility:rendered?'visible':'hidden'}}/></div>
    {rendered&&<details className="pdf-document-text"><summary>Read or copy page text</summary><pre>{text}</pre></details>}
  </section>;
}
