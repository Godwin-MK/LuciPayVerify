# LuciPay Verify

Android app for the Safaricom Neon Ultra 2 that reads incoming M-Pesa payment
SMS, stores only the extracted fields, and verifies them against LuciCorp
expected payments.

For step-by-step instructions on connecting the phone to the LuciCorp API, see
[CONNECTING.md](CONNECTING.md).

## Requirements

- Java (no Kotlin), XML layouts (no Compose)
- minSdk 26, targetSdk 37
- Plain SQLite (no Room), `EncryptedSharedPreferences` for credentials
- HTTP or HTTPS API access (configurable in the app)

## Build

```bash
export JAVA_HOME=/home/lucien/Projects/android-studio-rabbit2-patch1-linux/android-studio/jbr
export ANDROID_HOME=/home/lucien/Android/Sdk
export PATH="$JAVA_HOME/bin:$PATH"
./gradlew testDebugUnitTest assembleDebug
cp app/build/outputs/apk/debug/app-debug.apk releases/
```

Install with:

```bash
adb install -r releases/phase2-app-debug.apk
```

## Server setup (LuciCorp)

The verification API lives in `../pharmacore-serverless`. Apply the new
migration and restart the API before using the app:

```bash
cd ../pharmacore-serverless
set -a; . ./.env; set +a
.venv/bin/python manage.py migrate
```

Cash/card/insurance/bank POS sales are fully paid. Selecting **Mobile money**
at POS asks for the masked payer phone (for example `0799***215`) and creates the
expected payment automatically: its `reference` is the sale number printed on the
receipt. The sale is `PENDING_VERIFICATION` and stays out of sale history and
reports until the app verifies the M-Pesa SMS; stock is deducted at checkout and
restored only if the cashier cancels it from **Pending verification**.

For a sale recorded elsewhere with an outstanding balance (for example in Django
admin), create an expected payment there or via:

```
POST /payments/expected
{
  "sale_id": 123,
  "reference": "EXP-1001",
  "payer_phone_masked": "0799***215",
  "method": "MOBILE_MONEY"
}
```

`expected_amount` is always set to the sale's current outstanding balance.

The app syncs with `GET /payments/expected?status=PENDING&method=MOBILE_MONEY`
and uses each row's live `outstanding_amount` as the verification amount.

## Phone setup

1. Open the app and grant SMS, notification and (on boot) permissions.
2. Tap **Settings** and enter:
   - API base URL, e.g. `http://192.168.1.50:8001` or `https://pay.lucicorp.example`
   - LuciCorp username and password (must have admin, manager or cashier role)
   - Sync interval in minutes (1–1440, default 15)
3. Tap **Test connection** to confirm login works, then **Save**.

Credentials and session cookies are stored in Keystore-backed encrypted
preferences. The raw SMS body is never stored or sent to the server — only
the transaction ID, amount, masked payer phone and expected reference.

## Verification flow

1. The foreground service keeps the app alive and runs periodic syncs.
2. Each sync fetches pending expected payments and stores them locally.
3. For each unverified captured SMS payment, the app finds expected payments
   with a matching amount and masked payer phone, then calls
   `POST /payments/verify` for each candidate.
4. The server recomputes the outstanding balance and matches the reference and
   phone. On success it writes a `Payment` whose `reference` is the M-Pesa
   transaction ID, marks the expected payment `MATCHED`, and moves a pending POS
   sale to `COMPLETED` so it enters sale history.
5. Mismatches are returned as HTTP `200` with `status: "MISMATCH"` and a
   machine-readable `reason`. Retries are idempotent on transaction ID.
6. A `MISMATCH` with `reason: "UNSUPPORTED_PAYMENT_METHOD"` is terminal: that
   expected payment is flagged locally and never offered as a candidate again.
   `MATCHED` responses include `payment_method` (always `MOBILE_MONEY` here).

A POS mobile-money sale writes no payment at checkout; manual payment entry still
rejects `MOBILE_MONEY`. `/payments/verify` is the only API path that writes
mobile-money payments.
The main screen shows sync status and a verification badge on each payment.

## Current parser support

Only received-money M-Pesa SMS is implemented. Sent/paybill M-Pesa and bank
transfer formats are deferred until sample messages are provided.

## Test results

- Android unit tests: 4 passed (`./gradlew testDebugUnitTest`)
- Backend tests: 33 passed (`pytest -q` in `pharmacore-serverless`)
