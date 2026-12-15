# ClearLedger Android App (Java 17 + Gradle)

Offline-first personal finance, double-entry transfer, and debt ledger for Android.

## Key Capabilities
- **Daily Expenses & Incomes**: Categorized cashflow tracking linked to specific asset or liability accounts.
- **Asset & Liability Accounts**: Cash, Bank, Investment (Assets) and Credit Card, Loan Facility (Liabilities).
- **Atomic Transfers**: Move funds across any two accounts (e.g., Bank to Credit Card payoff, Bank to Cash withdrawal) with atomic Room `@Transaction` guarantees.
- **Loans & Receivables**: Track money borrowed (`LOAN_PAYABLE`) and money lent (`RECEIVABLE`) with APR, due dates, partial settlements, and automatic balance synchronization.
- **Import & Export**: RFC-4180 CSV and full JSON backup export/import via Android Storage Access Framework (`CreateDocument` / `OpenDocument`).
- **Internationalization**: Per-app runtime language switching (`en`, `es`, `ta`, `hi`, `fr`) via `AppCompatDelegate.setApplicationLocales` and locale-aware currency formatting.

## Configuration (`app.env`)
All build-time and runtime defaults (`APP_NAME`, `APP_ID`, `DB_NAME`, `DEFAULT_LOCALE`, `DEFAULT_CURRENCY`, `SUPPORTED_LOCALES`, `SUPPORTED_CURRENCIES`, `SEED_DEMO_DATA`, `DEFAULT_LOAN_DUE_DAYS`, `RECENT_TX_LIMIT`, export filenames, and SDK targets) are loaded by `app/build.gradle` from `app.env` (falling back to `app.env.example`) and exposed via `BuildConfig`.

## Requirements
- **JDK**: Java 17
- **Gradle**: 8.6 (AGP 8.3.2)
- **Android SDK**: `compileSdk 34`, `minSdk 26`

## Build & Test
```bash
# Run Java 17 unit tests
./gradlew testDebugUnitTest

# Build debug APK
./gradlew assembleDebug
```
