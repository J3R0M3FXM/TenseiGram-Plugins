# Invoice Text Wrapping — 13.2.24

Prepared from the invoice screenshot reported on December 16, 2026. This change is not built into a new APK or deployed yet.

The previous canvas wrapper broke every string by character width, splitting normal words such as “charge” between lines. The replacement wraps at word boundaries and uses grapheme boundaries only for a single token that cannot fit the complete column. Explicit address line breaks are preserved. A content-sized canvas replaces the fixed 3:4 canvas, with compact outer margins and a constant readable text scale; longer orders expand vertically. The measured height of each wrapped section moves the following table/card content down.

Validation covers the complete delivery note, a long multi-line customer name/address, column bounds, spacing before the item table, explicit CRLF/newline handling, long unbroken references, and complete emoji grapheme clusters. Padding checks confirm a compact fixed top/side margin, complete footer bounds, and unchanged text scale as the order grows. The actual invoice renderer was also inspected in a browser using the official logo and a clearly marked non-payable sample QR.

The native production web assets are regenerated for the next APK. Release generation/publication remains pending.
