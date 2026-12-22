"use client";

import { useEffect, useRef, useState } from "react";
import SecretaryBroadcastPanel from "./secretary-broadcast-panel";

type ChatDraft = { target: string; message: string };

export default function OneGramBroadcast() {
  const [post, setPost] = useState<ChatDraft | null>(null);
  const dialog = useRef<HTMLDialogElement>(null);
  useEffect(() => {
    const bridge = (window as any).Telegram?.WebView;
    if (!(window as any).__ONEGRAM_EMBEDDED_UI__ || !bridge?.onEvent || !bridge.offEvent || !bridge.postEvent) return;
    const receive = (...args: unknown[]) => {
      const draft = args.at(-1) as ChatDraft;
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
  return <dialog ref={dialog} aria-label="Post with inline buttons" onClose={() => setPost(null)}
    className="mx-auto my-auto w-full max-w-[430px] max-h-[90dvh] overflow-y-auto bg-white text-slate-900 backdrop:bg-slate-950/80">
    <div className="secretary-configurator p-3">
      <button type="button" className="control-mini w-full" onClick={() => dialog.current?.close()}>Close broadcast</button>
      <p className="font-mono">Plain text copied from chat. Your original draft stays in OneGram. Posting uses the PRIME bot.</p>
      <SecretaryBroadcastPanel key={JSON.stringify(post)} initialPost={post}/>
    </div>
  </dialog>;
}
