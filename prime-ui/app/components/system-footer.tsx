"use client";
import {useEffect,useRef} from 'react';
const NOTICE='USE OF PRIME SYSTEM IS PROPRIETARY. DO NOT DISTRIBUTE OR COPY.';
export default function SystemFooter() {
  const footer=useRef<HTMLElement>(null);
  const text=useRef<HTMLParagraphElement>(null);
  useEffect(()=>{
    let alive=true;
    const canvas=document.createElement('canvas');
    const fit=()=>{
      if(!alive||!footer.current||!text.current||footer.current.clientWidth===0)return;
      const ctx=canvas.getContext('2d');if(!ctx)return;
      // Measure with the same family and weight that are rendered. Keeping this
      // in sync is what makes the tracking calculation fill the strip cleanly.
      ctx.font=`600 100px 'Roboto Condensed', sans-serif`;
      const width=ctx.measureText(NOTICE).width;
      const available=Math.max(0,footer.current.clientWidth-12);
      if(width>0&&available>0){
        const size=Math.min(18,available*100/width);
        const rendered=width*size/100;
        const tracking=Math.max(0,(available-rendered)/Math.max(1,NOTICE.length-1));
        text.current.style.setProperty('--prime-footer-font-size',`${size.toFixed(2)}px`);
        text.current.style.setProperty('--prime-footer-letter-spacing',`${tracking.toFixed(3)}px`);
      }
    };
    const observer=new ResizeObserver(fit);
    if(footer.current)observer.observe(footer.current);
    void document.fonts.ready.then(fit);
    window.addEventListener('resize',fit);fit();
    return()=>{alive=false;observer.disconnect();window.removeEventListener('resize',fit);};
  },[]);
  return <footer ref={footer} id="system-wide-proprietary-footer" data-system-footer="true" className="fixed bottom-0 left-0 right-0 max-w-[430px] mx-auto z-50 bg-slate-900 text-white py-1 px-0 text-center pointer-events-auto select-none"><p ref={text} className="prime-system-footer__text">{NOTICE}</p></footer>;
}
