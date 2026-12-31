"use client";
import { useRef, useState } from "react";
import { callServerless, getTelegramServerlessSession, uploadStaffImage } from "@/lib/telegram-serverless-client";
import { uploadLibraryAsset, assetAccessUrl } from "@/lib/asset-library";

export type ComposerPost = {
  id: string; owner: string; nonce: string; message: string;
  targets: { id: string; name: string }[];
  buttons: { text: string; url: string; row: number }[];
  mediaType: "none" | "photo" | "video";
};

export default function ComposerDelivery({ post, done }: {
  post: ComposerPost; done: (sent: boolean) => void;
}) {
  const lock = useRef(false);
  const [progress, setProgress] = useState("");
  const [results, setResults] = useState<Record<string, string>>({});
  const [retryAccess, setRetryAccess] = useState(false);
  const blocked = (value?: string) => !!value && /^(Bot cannot reach|Check bot membership)/.test(value);
  const [error, setError] = useState("");
  const file = useRef<File | null>(null);
  const video = useRef<Awaited<ReturnType<typeof uploadLibraryAsset>> | null>(null);
  const uploadedPhoto = useRef<string>("");
  const mediaPath = "/__composer/" + post.nonce;
  const complete = post.targets.every(peer => results[peer.id] === "Sent");
  async function send() {
    if (lock.current || complete) return;
    lock.current = true;
    setError("");
    setProgress("Checking access…");
    try {
      const session = await getTelegramServerlessSession();
      if (!session.authenticated || !session.isAdmin || String(session.tgUserId) !== post.owner)
        throw Error("Open PRIME Admin with the same Telegram account as Composer.");
      let media = "";
      for (const [index, peer] of post.targets.entries()) {
        setProgress("Checking " + (index + 1) + " of " + post.targets.length);
        const operationKey = "composer_" + post.id + "_" + peer.id;
        const mark = (value: string) => setResults(old => ({ ...old, [peer.id]: value }));
        if (results[peer.id] === "Sent") continue;
        if (!retryAccess && blocked(results[peer.id])) continue;
        let stage = "status";
        try {
          // Use the same durable key across retries, WebView reloads and app restarts.
          const previous = await callServerless<{status:string}>("sendSecretaryBroadcast", {action:"status", operationKey});
          if (previous.status === "sent") { mark("Sent"); continue; }
          if (previous.status !== "not_found") { mark("Unconfirmed · check Telegram"); continue; }
          stage = "attachment";
          if (!media && post.mediaType !== "none") {
            setProgress("Preparing attachment…");
            if (!file.current) {
              const response = await fetch(mediaPath, { cache: "no-store", redirect: "error" });
              const blob = await response.blob();
              if (!response.ok || !blob.size || !/^(image|video)\//.test(blob.type))
                throw Error("Cannot read this attachment. Reopen the Composer draft.");
              file.current = new File([blob], post.mediaType === "photo" ? "post.jpg" : "post.mp4", {type:blob.type});
            }
            if (post.mediaType === "photo") {
              uploadedPhoto.current ||= await uploadStaffImage(file.current, "media-gallery");
              media = uploadedPhoto.current;
            } else {
              video.current ||= await uploadLibraryAsset(file.current, percent => setProgress("Uploading " + percent + "%"));
              media = await assetAccessUrl(video.current);
            }
          }
          stage = "send";
          setProgress("Sending " + (index + 1) + " of " + post.targets.length);
          const result = await callServerless<{status:string}>("sendSecretaryBroadcast", {
            action:"composer", operationKey, target:peer.id, message:post.message,
            buttons:post.buttons, mediaType:post.mediaType, media,
          }, 60000);
          mark(result.status === "sent" ? "Sent" : "Unconfirmed · check Telegram");
        } catch (e: any) {
          if (stage === "attachment") throw e;
          if (stage === "status") { mark("Status unavailable · no send attempted"); continue; }
          if (/chat not found|bot was blocked|bot can't initiate/i.test(e?.message || "")) {
            mark(peer.id.startsWith("-") ? "Check bot membership and posting rights" : "Bot cannot reach this chat · verify ID and bot access");
            continue;
          }
          // A lost response can follow a successful send. Only read the receipt here.
          const receipt = await callServerless<{status:string}>("sendSecretaryBroadcast", {action:"status", operationKey}).catch(() => null);
          if (receipt?.status === "sent") mark("Sent");
          else mark(receipt?.status === "not_found" ? (e?.message || "Send failed") + " · no receipt" : "Unconfirmed · check Telegram");
        }
      }
    } catch (e: any) { setError(e?.message || "Could not prepare this post."); }
    finally { setRetryAccess(false); lock.current = false; setProgress(""); }
  }

  return <div className="space-y-3">
    <h2>Review Telegram post</h2>
    <p>PRIME bot sends to each destination below. People must have started the bot. Groups and channels must allow the bot to post.</p>
    {post.mediaType === "photo" && <><img className="w-full max-h-48 object-contain" src={mediaPath} alt="Attached photo"/><p>Sending uploads this photo to the public PRIME media library.</p></>}
    {post.mediaType === "video" && <p>Sending uploads the attached video to PRIME storage for delivery.</p>}
    {post.message.trim() && <p className="whitespace-pre-wrap break-words">{post.message}</p>}
    <div className="space-y-1">
      {Array.from(new Set(post.buttons.map(button => button.row))).map(row =>
        <div key={row} className="flex gap-2">{post.buttons.filter(button => button.row === row).map((button,j) =>
          <div className="flex-1 min-w-0 text-center p-2 bg-slate-100 rounded-lg break-words" key={j}>
            <strong>{button.text}</strong><div className="font-mono text-xs break-all">{button.url}</div>
          </div>)}</div>)}
    </div>
    <ul aria-live="polite">{post.targets.map(peer => <li key={peer.id} className="py-2 border-b break-words">
      {peer.name} <span className="font-mono">{peer.id}</span> · {results[peer.id] || "Ready"}
    </li>)}</ul>
    {Object.values(results).includes("Sent") && !complete &&
      <p>Sent destinations will be skipped on retry, even if this draft changes. Create a new draft for a new post.</p>}
    {Object.values(results).some(blocked) && <label className="block"><input type="checkbox" disabled={!!progress} checked={retryAccess} onChange={event => setRetryAccess(event.target.checked)} /> Include inaccessible chats after fixing bot access</label>}
    {error && <p role="alert">{error}</p>}
    {progress && <p role="status">{progress}</p>}
    {complete ? <button className="control-mini w-full" onClick={() => done(true)}>Finish and continue in Composer</button>
      : <button className="control-mini w-full" disabled={!!progress} onClick={send}>{Object.keys(results).length ? "Check and retry unsent posts" : "Send via PRIME bot"}</button>}
    {!complete && <button className="control-mini w-full" disabled={!!progress} onClick={() => done(false)}>Back to Composer</button>}
  </div>;
}
