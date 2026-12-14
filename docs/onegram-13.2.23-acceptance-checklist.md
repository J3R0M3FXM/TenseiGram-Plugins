# OneGram 13.2.23 — Acceptance Checklist

This is the combined scope requested on December 14, 2026. Do not publish a partial update as if the TGCloud backend had also been deployed.

- [ ] Publication History: open from Composer’s folder menu. Check All, Published and Needs Review; date/time rows must wrap, and View Details must show upload/confirmation times. Only the current account’s history appears. Clearing history must retain scheduled posts.
- [ ] UI copy and buttons: check Post Now, Schedule, Save Draft, Edit Link and Remove Link. Titles/actions use Title Case; body/helper text uses sentence case. All three composer actions remain in one row with consistent height and spacing.
- [ ] Numbered lists: type a first item and press Enter repeatedly; numbering must continue through 10 and 11. Insert an item in the middle and check following numbers. Edit a number manually. Enter on an empty numbered item exits the list.
- [ ] Bullets: Enter continues bullets; Enter on an empty bullet exits. Applying/toggling a list across selected paragraphs must preserve words and formatting.
- [ ] Links: select linked words or place the cursor within the link. Use Edit Link or Remove Link. Removing the URL must preserve the words and independent bold/italic formatting.
- [ ] New POS customer: create an invoice using a numeric Telegram ID without an existing shop profile. In OneGram, test a public @handle resolved through the logged-in Telegram account. Printable invoice generation is separate from Telegram delivery; a recipient must be reachable before Send to Customer can succeed.
- [ ] POS invoice: check the centered instruction on the dark bar. Beside the QR, verify amount, invoice number and the delivery note. Test both delivery paid at checkout and delivery paid to the courier; the amount due now must match the saved order.
- [ ] Pricing matrix: generate from 0.10 and 1.00 anchors. Review uniquely suggested existing-variant matches and choose ambiguous mappings explicitly. Apply and Save Prices must write and read back the persisted prices before showing success. New products still require Save Product.
- [ ] Price propagation: open the Shop and POS after applying a matrix. Check the same variant’s display price, cart price and authoritative POS quote. An existing invoice retains its original saved amount. Stock, images, names and other variant settings must remain intact.
- [ ] Bulk bases: displayed quantities 1.50 / 2.00 / 2.50 / 5.00 use net pricing bases 1.30 / 1.70 / 2.20 / 4.70. Review the displayed preview before applying actual selling prices.
- [ ] Session retention: enter a POS order, switch to Chats and return. Shop/Admin must remain loaded in the same app session; keep existing authentication and account isolation.
- [ ] APK update: verify the package/signing key match the deployed 13.2.22 build and the version code increases. Install over the existing app without uninstalling.

## Current validation notes

Targeted tests cover native list/link handling, guest invoice IDs/handles, invoice drawing/QR bounds, delivery notes, immutable checkout recovery, saved matrix prices, inventory/media preservation and concurrent product edits. The Android UI/compile gate must pass before APK delivery.

The source archive embedded in `prime-ui` omits most TGCloud modules, so its full serverless release validator cannot run end to end against that snapshot. The available canonical Sandbox’s full validator also has an existing Orders detail-error regression in an untouched component. Do not bypass either gate or deploy an old full-tree snapshot over the phone. Retrieve and reconcile the phone’s current reviewed source and run its release validation before promoting a targeted TGCloud release.
