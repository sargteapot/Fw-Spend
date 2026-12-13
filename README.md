# FW Spend
Simple offline Android expenditure tracker: final NZD amount, merchant, date/time, optional custom category. History, edit/delete, total, stats by week/month/year/all time and category. Receipt scanning via camera or image picker with bundled on-device ML Kit; review suggestions before saving. Temporary camera images are discarded. No cloud account, ads, budgets or bank access.

JDK 17, SDK 35, Gradle 8.9. Package nz.co.fordwalls.fwspend. Permanent signed workflow requires FW_SPEND_KEYSTORE_B64 and FW_SPEND_KEY_PASSWORD, PKCS12 alias fw-spend. Keep original key/password securely backed up. Never commit credentials. Manual full JSON backup and replacement restore, plus spending CSV export. Exported files are unencrypted; choose private storage. Uninstall clears local records unless backed up. Device tests pending.

Planning: savings goals with manual saved balances and optional target dates; wishlist estimated prices; upcoming and overdue bills, once or recurring weekly/fortnightly/monthly/yearly. Plans are not expenditure. Confirm actual purchase/payment to atomically record it in history; recurring bills advance one occurrence. No notifications, bank connection or automatic payments.

Official logo included. Signed builds publish versioned alpha APKs and checksums when verification succeeds. FW Hub distribution requires independent catalogue verification.
