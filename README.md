# FW Spend
Simple offline expenditure tracker for Android: final amount paid (NZD), where, date/time. Newest-first history, total, edit and delete. No accounts, ads, budgets, categories, bank access or network permission.

## Build
JDK 17, SDK 35, Gradle 8.9. Application ID nz.co.fordwalls.fwspend.
The release workflow requires permanent signing secrets FW_SPEND_KEYSTORE_B64 and FW_SPEND_KEY_PASSWORD. PKCS12 alias fw-spend, same key/store password. Keep the original keystore and password securely backed up outside GitHub. Never commit either. See docs/HANDOVER.md.
No backup or export yet; uninstalling clears local spending records. Do not use irreplaceable data until signed upgrades are tested.
