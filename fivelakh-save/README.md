# 5 Lakh Save (FiveLakhSave)

Jack's savings app: ₹5,00,000 target, bank balance auto-update from phone
notifications (no bank login), full balance history, income/expense, EMI list
with shortfall check, balance chart, daily saving reminder, optional PIN lock,
backup export/import (JSON).

- Package: `com.jack.fivelakh`
- Version: **2.0** (versionCode 11)
- APK: `FiveLakhSave-v2.apk` — 37,428 bytes
- SHA-256: `ab41d2dc0f41404567f8b9693541960f02ed726f36a77591c1ac28159819cf2e`

## ⚠️ Signature warning
v2.0 is signed with a NEW keystore (the original v1.9 keystore, cert
CN=FiveLakhSave SHA-256 `574419a6…2211`, was not available). It **cannot
update over v1.9** — export backup in the old app first if data is wanted,
uninstall the old app, install v2.0, then import the backup. Jack confirmed
data loss is not a problem, so a fresh install is also fine.
Future updates must use the v2.0 keystore kept locally (never in GitHub).

## v2.0 fix (bank balance history)
- Every bank notification creates a dated history entry, even if the balance
  did not change (v1.9 skipped zero-difference entries).
- Savings total moves by change vs the same bank's previous balance
  (v1.9 compared against the whole savings total → wrong amounts).
- Parser finds available balance first, removes that span, then finds the
  transaction amount — balance/amount can no longer be swapped.
- Listener reads title+text+bigText+subText+textLines together; dedupe only
  exact repeats; EMI/loan debit messages are no longer dropped.
- Main Account defaults to IDBI Bank on fresh install; bank-name aliases
  (Axis vs Axis Bank) normalised. Manual balance entries can be edited.

## Added in v2.0
Goal date with per-day/per-month amount, daily reminder notification,
income/expense quick entry, EMI list + 30-day total + balance shortfall,
balance chart (canvas), optional PIN lock.

## Build
`./build.sh` (needs the local toolchain + keystore; password from
`FIVELAKH_KEYSTORE_PASS` env or local `.keystore-pass`, never committed).
Parser tests: `test/TestBankParser.java` (14/14).
Binary APK/PNG cannot go through the GitHub text snapshot push; the APK is
delivered in chat and the launcher icon is reused from the original APK.
