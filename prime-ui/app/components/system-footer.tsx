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
      const style=getComputedStyle(text.current);
      ctx.font=`${style.fontWeight} 100px ${style.fontFamily}`;
      const width=ctx.measureText(NOTICE).width;
      if(width>0)text.current.style.setProperty('--prime-footer-font-size',`${Math.floor(Math.min(18,(footer.current.clientWidth-12)*100/width)*10)/10}px`);
    };
    const observer=new ResizeObserver(fit);
    if(footer.current)observer.observe(footer.current);
    void document.fonts.ready.then(fit);
    window.addEventListener('resize',fit);fit();
    return()=>{alive=false;observer.disconnect();window.removeEventListener('resize',fit);};
  },[]);
  return <footer ref={footer} id="system-wide-proprietary-footer" data-system-footer="true" className="fixed bottom-0 left-0 right-0 max-w-[430px] mx-auto z-50 bg-slate-900 text-white py-1 px-0 text-center pointer-events-auto select-none"><p ref={text} className="prime-system-footer__text font-roboto-condensed-semibold">{NOTICE}</p></footer>;
}
