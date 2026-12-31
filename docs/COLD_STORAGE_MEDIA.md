# Cold Storage media controls and thumbnails

Player gestures use one finger for horizontal seeking at every zoom level. Two
fingers pan the picture or pinch to zoom. Adding a second finger cancels an
uncommitted seek; lifting one finger after a pinch does not start a seek. Vertical
one-finger swipes control brightness and volume. Double-tap skips remain unchanged.

Previews use an 8 MiB memory cache and a private, account-owner-scoped disk cache
of JPEG thumbnails. The disk cache survives normal app closure and restart, has a
32 MiB limit per owner and rejects entries above 512 KiB. It is Android cache
storage, so Android or Clear Cache can remove it. File identity, size and creation
time form the version key; renaming a file does not regenerate its preview.

Disk cache reads have a separate executor from frame decoding and remote reads.
Local image/video/PDF previews are generated at a bounded resolution. Cloud
thumbnail results are copied into this cache so cached tiles do not depend on
finishing the next server synchronization. Document messages without supplied
thumbnails are retained for fallback generation. Missing image/video previews can
be extracted through memory-only range reads; unavailable supplied thumbnails get
a delayed fallback. Video extraction tries multiple frame positions. Originals
and playback buffers are never written to this thumbnail cache.

Remote fallback uses the production account-bound stream, permits up to 8 MiB of
decoder reads and checks an 8-second deadline between reads. An individual network
request still has the transport's timeout. Unavailable, unsupported or corrupt
media keeps the file type icon and can be retried on a later bind. Closing the
view cancels active remote preview sources and releases their memory buffers.

Validation includes execution of the production touch handler for zoomed forward
and backward seeks, two-finger pan/pinch, cancellation, track changes and finger
transitions. Cache tests cover reopening, owner/version isolation, eviction,
corrupt-entry recovery and size limits. The production remote thumbnail source is
tested with random access, end-of-file, close, read budgets and deadlines. Android
instrumentation checks JPEG cache reopening and video-frame extraction through
the production memory transport with generated media. Full APK packaging and
phone acceptance are separate checks.
