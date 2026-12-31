"use client";

import { useEffect, useRef, useState } from "react";
import ComposerDelivery, { type ComposerPost } from "./composer-delivery";
import SecretaryBroadcastPanel from "./secretary-broadcast-panel";

type ChatDraft = { target: string; message: string };

export default function OneGramBroadcast() {
  const [post, setPost] = useState<ChatDraft | ComposerPost | null>(null);
  const dialog = useRef<HTMLDialogElement>(null);
  useEffect(() => {
    const bridge = (window as any).Telegram?.WebView;
    if (!(window as any).__ONEGRAM_EMBEDDED_UI__ || !bridge?.onEvent || !bridge.offEvent || !bridge.postEvent) return;
    const receive = (...args: unknown[]) => {
      const draft = args.at(-1) as ChatDraft;
      if (draft && typeof draft === "object" && "targets" in draft) {
        const batch = args.at(-1) as ComposerPost;
        if (/^[a-f0-9]{32}$/.test(batch.id) && /^[a-f0-9-]{36}$/.test(batch.nonce)
            && Array.isArray(batch.targets) && batch.targets.length && batch.targets.every(t => /^-?[1-9][0-9]{0,15}$/.test(t.id))
            && Array.isArray(batch.buttons) && batch.buttons.length && batch.buttons.length <= 12)
          setPost(batch);
        return;
      }
      if (typeof draft?.target !== "string" || !/^-[1-9][0-9]{0,15}$/.test(draft.target)
          || typeof draft.message !== "string" || !draft.message.trim()) return;
      if (dialog.current?.open && !window.confirm("Replace the open broadcast draft with this chat message?")) return;
      setPost({ target: draft.target, message: draft.message });
    };
    bridge.onEvent("onegram_broadcast_draft", receive);
    bridge.postEvent("onegram_composer_ready", false, {});
    return () => bridge.offEvent("onegram_broadcast_draft", receive);
  }, []);
  useEffect(() => {
    if (post && !dialog.current?.open) dialog.current?.showModal();
  }, [post]);

  if (!post) return null;
  const finish = (sent:boolean) => {
    if (!("targets" in post)) return;
    (window as any).Telegram.WebView.postEvent("onegram_composer_done", false, {nonce:post.nonce, sent});
    setPost(null);
  };
  return <dialog ref={dialog} aria-label="Post with inline buttons" onCancel={e => { if ("targets" in post) e.preventDefault(); }} onClose={() => setPost(null)}
    className={`mx-auto w-full max-w-[430px] overflow-y-auto overscroll-contain bg-white text-slate-900 backdrop:bg-slate-950/80 ${
      "targets" in post ? "inset-0 my-0 h-full max-h-full p-0 border-0" : "my-auto max-h-[90dvh]"
    }`}>
    <div className="secretary-configurator p-3">
      {"targets" in post ? <ComposerDelivery post={post} key={post.nonce} done={finish}/> : <>
      <button type="button" className="control-mini w-full" onClick={() => dialog.current?.close()}>Close broadcast</button>
      <p className="font-mono">Plain text copied from chat. Your original draft stays in OneGram. Posting uses the PRIME bot.</p>
      <SecretaryBroadcastPanel key={JSON.stringify(post)} initialPost={post}/>
      </>}
    </div>
  </dialog>;
}
