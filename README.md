# FW Spend
Simple offline Android expenditure tracker: final NZD amount, merchant, date/time, optional custom category. History, edit/delete, total, stats by week/month/year/all time and category. Receipt scanning via camera or image picker with bundled on-device ML Kit; review suggestions before saving. Temporary camera images are discarded. No cloud account, ads, budgets or bank access.

JDK 17, SDK 35, Gradle 8.9. Package nz.co.fordwalls.fwspend. Permanent signed workflow requires FW_SPEND_KEYSTORE_B64 and FW_SPEND_KEY_PASSWORD, PKCS12 alias fw-spend. Keep original key/password securely backed up. Never commit credentials. No export/backup yet; uninstall clears records. Build and device tests pending.
