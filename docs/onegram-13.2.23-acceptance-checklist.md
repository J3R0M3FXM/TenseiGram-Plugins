# OneGram 13.2.23 — Acceptance Checklist

This is the combined scope requested for the December 15, 2026 update. Do not publish a partial update as if the TGCloud backend had also been deployed.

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
- [ ] Story audience: open My Story privacy, choose Everyone Except, select exclusions and confirm they remain selected after saving/reopening a draft.
- [ ] Scheduler: check the visible date, hour, minute and device time zone before confirming. Compare Scheduled For with Posted At in Publication History; confirmation time is shown separately.
- [ ] X review: open the OneGram X draft with both caption and media. Confirm the attachment appears before posting; a local OneGram draft is separate from X’s own Drafts folder. X still requires the user’s final Post action.
- [ ] Session retention: enter a POS order, switch to Chats and return. Shop/Admin must remain loaded in the same app session; keep existing authentication and account isolation.
- [ ] APK update: verify the package/signing key match the deployed 13.2.22 build and the version code increases. Install over the existing app without uninstalling.

## Validation and release evidence

- Android run 49337682995 passed all 22 UI checks, ARM64 compilation, APK native runtime checks and all 120 embedded production UI asset checks.
- The packaged update report confirms `com.tensei.pluginlab`, version code 73255, and the same signing key as 13.2.22 (73245).
- Local tests cover list/link behavior, guest invoice IDs/handles, invoice layout, matrix persistence, stock/media preservation and concurrent edits. The current phone POS endpoint also passed the isolated checkout/idempotency tests.
- The normal TGCloud frontend was reconstructed from all 320 current phone frontend build-input hashes and retains its normal `/` asset base. The phone release gate passed against its full current backend and verified all 120 resulting asset hashes before promotion and deployment.
- No real order, customer message, or product-price change was submitted during isolated tests. Test actual selling prices explicitly before pressing Apply and Save Prices.

APK SHA-256: `2bac5716e97a1a5b6002e55a8c170a25eab8b9175c529ba4d720ca2d14af412a`.

TGCloud deployment succeeded on December 15, 2026 at 12:58 PM Manila time. Sandbox and Checkout are clean and aligned at commit `7192f3057ec499777af54b26d8b0d81018c721d2`. The remote app reached its module cap; the deployed bundle embeds the unchanged, validated price helper in the existing Products endpoint. Its endpoint Admin gate and SQLite price regressions passed again after packaging. No remote modules, schemas or schedules were deleted or migrated.
