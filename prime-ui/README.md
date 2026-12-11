# Embedded PRIME UI

Original Shopfront and all 17 Admin modules, with the approved compact Admin design.

Production assets are committed under TMessagesProj/src/main/assets/prime-ui. They are served only at the HTTPS origin returned by Telegram messages.requestMainWebView for primenetworkphbot. The native Telegram bridge supplies signed initData; backend authentication and Admin authorization remain in the original source. No visual preview fixtures or auth bypass are packaged.

Rebuild with npm ci, npm run typecheck:miniapp, then env -u VITE_UI_PREVIEW npm run build:miniapp. Regenerate the manifest when copying dist into Android assets.

Source provenance: user's Prime-Sandbox-Source archive; video-metadata.js and order-delivery-payment.js were recovered from the existing Sandbox Git snapshot because the archive omitted tgcloud/lib. Preview-only fixtures are separate and excluded.
