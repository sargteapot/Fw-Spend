# FW Spend
Simple offline Android expenditure tracker: final NZD amount, merchant, optional purchase description, date/time, optional preset or custom category. History, edit/delete, total, stats by week/month/year/all time and category. Receipt scanning via camera or image picker with bundled on-device ML Kit; review suggestions before saving. Temporary camera images are discarded. No cloud account, ads, budgets or bank access.

JDK 17, SDK 35, Gradle 8.9. Package nz.co.fordwalls.fwspend. Permanent signed workflow requires FW_SPEND_KEYSTORE_B64 and FW_SPEND_KEY_PASSWORD, PKCS12 alias fw-spend. Keep original key/password securely backed up. Never commit credentials. Manual full JSON backup and replacement restore, plus spending CSV export. Exported files are unencrypted; choose private storage. Uninstall clears local records unless backed up. Device tests pending.

Planning: savings goals with manual saved balances and optional target dates; wishlist estimated prices; upcoming and overdue bills, once or recurring weekly/fortnightly/monthly/yearly. Plans are not expenditure. Confirm actual purchase/payment to atomically record it in history; recurring bills advance one occurrence. No notifications, bank connection or automatic payments.

Official logo included. Signed builds publish versioned alpha APKs and checksums when verification succeeds. FW Hub distribution requires independent catalogue verification.

FW interface: Falcon Blue, Mustang Red and Graphite, persistent dashboard period, settings, signed in-app updates via the FW Hub catalogue. Optional local FW Fuel integration: choose personal vehicles; new fills only by default or explicitly import earlier history. Original source IDs prevent repeat imports (including after deletion/backup). Same-day same-amount manual entries are conservatively skipped. No fuel write access, cloud sync, or automatic installation. Requires FW Fuel 0.26-alpha or newer. Imported expenses are a local snapshot, not a bidirectional ledger.

## v0.8-alpha
Daily, weekly, monthly and yearly spending graphs, exact period totals and previous complete period comparison; bill calendar through a chosen payday/date with overdue amounts and projected recurring dates kept separate; quick entry from recent purchases and explicitly saved favourites, merchant suggestions and optional category suggestions. All quick entries require confirmation. Favourites are device preferences, not yet included in data backup. No new database schema, permissions or automatic payments.

## v0.9-alpha
Optional weekly and monthly category limits with current recorded spending, remaining amount, near-limit and over-limit indicators. Limits never block transactions. Optional local daily bill reminders, chosen time and lead window, Android notification permission required. Inexact alarms may be delayed; reschedule on reboot, update and clock changes. No exact alarms or network notification service. Backup v4 includes limits and accepts older versions; restores pause reminders and Fuel sync. Fixed fuel-seen export ordering (source_id rather than nonexistent _id). Device testing pending.
