# Changelog

User-visible changes are recorded here. Pre-1.0 releases are experimental.

## Unreleased

## 0.2.0-alpha.12

- fix: slice payment instruments not getting recognised is fixed

## 0.2.0-alpha.11

- fix(ci): add run_sms_import_test.sh to public source allowlist
- updated the rule engine for slice instruments
- Added automated testing scripts with device over adb

## 0.2.0-alpha.10

- Added some fixes and option to manually add spends
- Realigned the UI for trends page
- Added per months spend grouping into different classes such as investment and expense
- feat(ui): add monthly budget tracker to spend tracker

## 0.2.0-alpha.9

- Fixed lin failures
- fix(ui): improve MonthDetailScreen layout and navigation

## 0.2.0-alpha.8

- Fixed the unclikable issue with lists

## 0.2.0-alpha.7

- Removed uneccessary tests
- Update test files: cleaned up obsolete tests, added PushSmsFromFileTest, updated UI test expectations.]

## 0.2.0-alpha.6

- fix(ui): resolve clickability and touch target disconnect in scrollable transaction lists

## 0.2.0-alpha.5

- feat(ui): add inline transaction edit panel and quick reclassify

## 0.2.0-alpha.4

- Pulling down on Home now refreshes the SMS inbox immediately instead of showing
  a one-time confirmation dialog.
- Classify transactions as spending, investment, transfer to self, or transfer to
  family from both the quick Categorize panel and full edit form. Non-expense
  entries stay in ledger history with a badge but are excluded from spend totals,
  method analytics, and repayment summaries. Existing self-transfers migrate to
  the transfer-to-self classification.

## 0.2.0-alpha.3

- Alpha builds now run automatically for every push to `main`; app behavior is
  unchanged in this release.

## 0.2.0-alpha.2

- Add pull-to-refresh SMS catch-up on Home. The first refresh offers a one-time
  inbox disclosure and checks the last two calendar months; later refreshes check
  only since the previous successful scan. Imported rows are committed as an
  undoable batch, uncertain records go to Review, and a snackbar summarizes the
  result. Failed, cancelled or denied scans leave the ledger and scan timestamp
  unchanged.

## 0.2.0-alpha.1

- Publish TxnSense under the `in.txnsense.app` package with a new persistent
  release signing identity and a self-hosted F-Droid repository.
- Earlier GitHub debug APKs were signed with ephemeral CI keys. They cannot be
  updated in place: uninstall the old debug build once before installing this
  release. Uninstalling deletes the local ledger.
- Network behavior is unchanged. The app still requests no Internet permission.

## 0.1.0-alpha.10

- Add Money out and Money in transaction filters. They work together with the
  existing purpose and origin filters.

## 0.1.0-alpha.9

- Show selected-month money in and money out on the dashboard; open the totals
  explanation from an accessible info button.
- Add a notification Categorize shortcut with category, payment purpose, and group
  share fields together. Label changes preserve financial details and review status.
- Wrap payment-purpose choices so every option is discoverable on narrow screens.

## 0.1.0-alpha.8

- Complete a review-response release hardening pass before packaging:
  - preserve exact timestamps when users edit only non-financial fields,
  keep imported/self-transfer records stable, and make source assignment safer for
  manual and imported entries.
- Add source-management UX and guided onboarding:
  - user-registered payment sources, per-transaction source attribution,
  and an explicit first-use guide.
- Improve reminders and review workflows with deterministic scheduling, cancellation
  and state refresh after app resume.
- Tighten parser behavior for common edge cases from Indian bank/card SMS, including
  known ICICI, BOB, Kotak, UPI and card variants; uncertain/unsupported forms stay
  in Review instead of silently auto-saving.
- Fix repayment/foreign-state presentation and unknown status handling, including
  improved totals behavior and clearer debt expectations.
- Add large-font/filter UX polish and additional regression coverage for
  repository and receiver flows.

## 0.1.0-alpha.6

- Parser version 6 adds researched Indian card/account-alert variants, including
  Kotak date-before-merchant, BOBCARD, SBI, Federal, IDFC FIRST and YES Bank card
  payments. Balance, available-limit, outstanding and cycle-total amounts are ignored.
  Unsupported foreign-currency card alerts and unfamiliar card layouts require review.
- Add regression cases for selected public-format variants across PNB, IndusInd,
  Indian Bank, NSDL, Punjab & Sind Bank, Kerala Bank and Bank of India. This is not
  a claim of complete bank coverage; source provenance and negative variants are
  recorded in the roadmap.
- Validated the three reported Kotak and BOBCARD alerts in the Android emulator.
  Automated evidence does not establish physical-device reliability or complete bank coverage.

## 0.1.0-alpha.5

- Add opt-in last-three-calendar-month SMS import in Settings, with separate inbox
  permission/disclosure, normalized preview, confirmation, duplicate checks,
  original receipt dates, cancellation and batch undo preserving edits. No import
  notification flood or raw SMS storage. Add non-destructive database migration 2→3.

- Recognize the bounded ICICI masked-account debit / named-recipient credit UPI
  template as one outgoing payment. Preserve conservative handling of mixed events,
  incoming credits and OTP/scheduled/negated messages.
- Expand bounded recognition for BOB Dr./Cr. payments, Axis and ICICI card spends,
  HDFC card-UPI/received/deposited/mandate alerts, Pluxee wallet spends and fees,
  posted and initiated refunds, card repayments and secondary payment receipts.
- Require movement evidence instead of treating credit/debit card product names
  or standalone processing text as transactions. Support compact INR amounts,
  single-digit wallet timestamps and balance/limit labels containing "is".
- Classify card repayments separately and exclude them from recorded totals.
  Keep supported merchant receipts and card-autopay confirmations in review to
  avoid automatically double-counting a corresponding bank/card alert. This is
  conservative review routing, not cross-source automatic reconciliation.
- Parser version is now 5. Existing saved records are not automatically changed;
  previously misclassified repayments can be corrected using Card Repayment.
- Old SMS are read only through
  the explicitly confirmed import flow; existing saved records are not reprocessed.
- Automated validation: 35 JVM tests and 24 distinct emulator tests passed before
  release preparation. Manual/physical-device testing is waived for this debug alpha,
  not claimed as completed. Install over the previous official alpha; do not uninstall.

## 0.1.0-alpha.4

- Separate Home from Settings, with recorded totals, date-grouped history and
  clearer review prompts. Keep existing 100-record history pagination.
- Simplify manual entry with money-in/out choices, native date/time pickers,
  optional advanced details, a keyboard-aware Save bar and a discard warning.
- Introduce a neutral teal light/dark theme and readable transaction labels.
  Widgets and general-use readiness are not part of this increment.

- Recognize structured `Spent Rs… On … Card … At … On …` and amount-first
  card-spend messages as card merchant debits, with masked last-four hints and
  merchant labels. Reject standalone spend chatter, offers and OTP messages.
- Exclude inline as well as newline-separated `Not You?` security instructions
  from transaction field inference. Preserve review handling for multiple amounts.
- Add an opt-in parser evaluation harness that loads private inputs externally;
  no message corpus is bundled in the app or committed to the public repository.

Known limitations: messages describing both the user's account being debited and
the recipient being credited can still be rejected. Add missed transactions manually.
Parser coverage and PRD accuracy targets are not independently human-verified.
Physical-device testing, widgets, progressive history loading and field-level
validation polish remain pending. No raw SMS history is retained for reprocessing.
Install over the previous official alpha; do not uninstall an important ledger.

## 0.1.0-alpha.3

Includes the alpha.2 improvements below and fixes a small-screen layout issue:
the ledger page scrolls and reserves visible height for transaction history instead
of letting the controls shrink it to zero. Alpha.2 was withheld as an unpublished
draft after this issue was found during final artifact verification.

## 0.1.0-alpha.2 (unpublished draft)

### Parser reliability

- Recognize structured sent-payment messages with a masked source account and recipient.
- Exclude available-balance abbreviations from transaction amounts, without discarding
  a later transaction amount simply because a balance appeared earlier.
- Preserve known direction, status and channel when transaction amounts are ambiguous.
- Extract masked account hints and conservative recipient labels from supported templates;
  persist those labels in the encrypted ledger.
- Exclude the structured "Not You?" security footer from channel inference.
- Add synthetic parser and encrypted-storage regressions. Existing SMS records are not
  reprocessed; manual corrections remain authoritative.
- Keep the SQLCipher connection password valid until database close so additional
  pooled connections can open; still clear temporary input buffers immediately.

### Ledger completeness

- Browse all saved records in 100-record pages with stable ordering for equal timestamps.
- Apply review/manual/edited filters before pagination so older matches remain accessible.
- Show today's debit and credit totals alongside monthly totals, independently of the
  current history page or filter. Exclude transfers and non-final/review records.
- Verify history beyond 500 records and daily boundaries, edits and deletions using
  synthetic records in isolated encrypted test databases.

### Refund/reversal links

- Link full-amount adjustments only with one eligible original sharing an explicit
  reference hash, SMS sender, masked account and known channel. Ambiguous, partial,
  differently-sourced or unmatched adjustments stay reviewable.
- Show a link to the original record. Linked reversals exclude the original debit
  from totals; refunds remain separate debit/credit entries, not net spending.
- Remove automatic links on edits/deletions; never change a user's corrected fields.
- Migrate encrypted schema 1 to 2 by adding nullable fields, preserving old records
  and corrections. Older records have no reference hashes and cannot be backfilled
  because raw SMS is not retained.

### Permission and navigation reliability

- Refresh capture/notification availability and ledger totals when the activity resumes.
- Explain blocked Android notifications and provide a notification-settings shortcut;
  capture and manual entry remain independent of notification availability.
- Consume notification navigation requests so they do not replay after recreation.
- Handle deleted-record notification actions without leaving a stale edit form open.
- Return to the newest history page after saving a manual entry or correction.
- Verify notification PendingIntent targeting/recreation, deleted-record handling,
  notification failure isolation, and background system-SMS capture on the emulator.
  OEM behavior and real-device latency still require validation.

### Alpha.2 candidate validation

- Add isolated encrypted-storage concurrency checks: duplicate deliveries produce
  one save callback, corrections survive concurrent duplicate capture, simultaneous
  edits preserve a complete audit chain, and capture/erasure races leave no database
  or keys behind. New explicit manual entry remains usable after erasure.
- Candidate version `0.1.0-alpha.2` / code 2 uses the persistent alpha signing identity.
- In-place installation over the published alpha.1 APK passed on an isolated Android
  16 emulator without uninstalling. Edited record, correction history, encryption keys
  and schema migration survived, including a subsequent cold process restart.
- Physical-device validation remains pending; emulator results are not an OEM guarantee.
- Verify 20 synthetic three-segment SMS deliveries, each producing one transaction
  and a notification, on the isolated Android 16 emulator. Observed median/p95/max:
  149/217/1,830 ms without a concurrent build. An earlier run exceeded five seconds;
  this sample does not close the real-device latency gate.
- Verify SMS restarts an ordinarily killed background app process and saves/notifies
  a credit while preserving the pre-existing upgraded ledger record. Force-stop,
  reboot and OEM battery restrictions are not covered by this check.

## 0.1.0-alpha.1

First open-source debug alpha.

### Added

- On-device parsing of new incoming financial SMS with visible review states.
- Encrypted Room/SQLCipher ledger and Android Keystore-protected secrets.
- HMAC source deduplication and save-before-notify native View/Edit notifications.
- Manual add, edit/confirm, correction history, delete and erase-all flows.
- Monthly summaries and filters for manual, review and edited records.
- Public build instructions, privacy documentation, contribution policy, CI and release workflow.

### Validation and limits

- Initial core verified with 10 JVM tests and 7 Android 16 emulator tests, including a
  synthetic system-SMS-to-record-and-notification path and real manual entry.
- Release/build CI results are linked from GitHub Actions; do not interpret JVM CI as
  a substitute for physical-device testing.
- Debug build only. No production accuracy guarantee, historical SMS import, backup,
  export, automated refund linking or verified physical-device support yet.
