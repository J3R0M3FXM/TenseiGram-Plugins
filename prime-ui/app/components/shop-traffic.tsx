"use client";
import { useEffect, useRef } from "react";
import { callServerless } from "@/lib/telegram-serverless-client";

const key="prime-promo-area";
function area(){
  try { return localStorage.getItem(key)||""; } catch { return ""; }
}
export function trackShop(event:string,region=area()){
  if(region==="off")return;
  // A device time zone is only a broad market signal. Never submit coordinates or a raw time zone.
  if(!region){
    try {
      const zone=Intl.DateTimeFormat().resolvedOptions().timeZone;
      region=zone==="Asia/Manila"?"Philippines (Time Zone)":zone==="Asia/Singapore"?"Singapore (Time Zone)":zone==="Asia/Tokyo"?"Japan (Time Zone)":"";
    }catch{}
  }
  void callServerless("getTelegramSession",{action:"traffic",event,area:region},10000).catch(()=>{});
}
export function useShopTraffic(active:boolean,screen:string,product:string|undefined,checkout:boolean,query:string,category:string,cartCount:number){
  const state=useRef({active:false,screen:"",product:"",checkout:false,category:"All",cartCount:0});
  useEffect(()=>{
    if(!active)return;
    const prev=state.current;
    const screens:Record<string,string>={shop:"Shop Open",account:"Account",orders:"Order History",cart:"Cart Open",support:"Support",media:"Media"};
    if(prev.screen!==screen&&screens[screen])trackShop(screens[screen]);
    if(product && product!==prev.product)trackShop("Product View");
    if(checkout&&!prev.checkout)trackShop("Checkout Started");
    if(prev.active&&cartCount>prev.cartCount)trackShop("Add to Cart");
    if(category!=="All"&&category!==prev.category)trackShop("Category Filter");
    state.current={active:true,screen,product:product||"",checkout,category,cartCount};
  },[active,screen,product,checkout,category,cartCount]);
  useEffect(()=>{
    if(!active||!query.trim())return;
    const timer=setTimeout(()=>trackShop("Search"),700);
    return ()=>clearTimeout(timer);
  },[query,active]);
}
