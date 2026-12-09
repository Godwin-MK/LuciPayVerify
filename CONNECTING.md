# Connecting LuciPay Verify to a LuciCorp server

The app talks **directly to the LuciCorp API on port 8001**. It does not use the
web frontend (port 5173) and needs no internet access as long as the phone and
the admin PC are on the same trusted LAN. The admin PC must stay powered on,
because it hosts the single API/database.

## 1. What you need

- The admin PC running `../pharmacore-serverless` with the API reachable on the LAN.
- The verification phone on the **same Wi-Fi/network** as that PC (no guest/AP isolation, no VPN split that hides the LAN).
- A LuciCorp login with role `admin`, `manager` or `cashier`. `accountant` can read expected payments but **cannot verify** them.
- At least one pending expected payment whose sale still has an outstanding balance (see [section 3](#3-create-a-payment-for-the-app-to-verify)).

## 2. Prepare the LuciCorp server

On the admin PC, find its LAN address (example used below: `192.168.1.50`):

```bash
ip -4 addr show | grep inet
# or: hostname -I
```

In `../pharmacore-serverless/.env`, add that address to the explicit host list.
Wildcards are rejected by the server:

```bash
DJANGO_ALLOWED_HOSTS=localhost,127.0.0.1,192.168.1.50
CORS_ORIGINS=http://192.168.1.50:5173
CSRF_TRUSTED_ORIGINS=http://192.168.1.50:5173
```

The native app does not use a browser, so CORS is not required for it, but the
SPAs and any browser-based testing still need their origins listed. If you serve
the API over plain HTTP with production settings, also set
`SECURE_SSL_REDIRECT=0` so login is not redirected to HTTPS. For anything beyond
a trusted office LAN, use HTTPS with a valid certificate instead.

Apply migrations and start the API so it listens on all interfaces:

```bash
cd ../pharmacore-serverless
set -a; . ./.env; set +a
.venv/bin/python manage.py migrate
make docker-up-lan          # publishes 8001 and 5173 on 0.0.0.0
```

`make api` is for local development only — it binds `127.0.0.1:8001`, which a
phone cannot reach. If you are not using Docker, run uvicorn explicitly:

```bash
.venv/bin/python -m uvicorn api.main:app --host 0.0.0.0 --port 8001 --reload
```

Open the API port only to your LAN (example with UFW):

```bash
sudo ufw allow from 192.168.1.0/24 to any port 8001 proto tcp
```

Check from another device on the same network:

```bash
curl -s http://192.168.1.50:8001/config
```

You should see JSON including `"currency_code": "KES"`. If you get a connection
refused/timeout, it is a binding/firewall/Wi-Fi problem; if you get
`DisallowedHost`, the IP is missing from `DJANGO_ALLOWED_HOSTS`.

## 3. Create a payment for the app to verify

Cash/card/insurance/bank POS sales are fully paid. Selecting **Mobile money** at
POS asks for the masked payer phone and creates the expected payment
automatically, using the sale number as the `reference` printed on the receipt.
The sale stays on **Pending verification** until the SMS is matched. For any
other sale with an outstanding balance (for example, entered in Django admin),
add an expected payment in Django admin or through the API:

```
POST /payments/expected
{
  "sale_id": 123,
  "reference": "EXP-1001",
  "payer_phone_masked": "0799***215",
  "method": "MOBILE_MONEY"
}
```

`expected_amount` is always derived from the sale's current outstanding balance —
do not send it. The `reference` must be the token the customer quotes in the
M-Pesa message, and the masked phone must match what the app extracts from the
SMS. The app only syncs rows with `status=PENDING` and `method=MOBILE_MONEY`.

All mobile money is verified this way: a POS sale may be created as
`MOBILE_MONEY`, but it writes no `Payment`; manual `POST /sales/{id}/payments`
still rejects `MOBILE_MONEY`. `POST /payments/verify` is the only API path that
writes a mobile-money payment.

## 4. Configure the phone

1. Install the APK (from a trusted build), e.g. `adb install -r releases/phase2-app-debug.apk`, and allow installation from unknown sources if sideloading.
2. Grant **SMS** permission. Allow notifications and ignore battery optimisation so the foreground sync service keeps running; enable the boot receiver if you want sync to resume after a restart.
3. Open **Settings** and enter:
   - **API base URL**: `http://192.168.1.50:8001` — scheme, IP/hostname and port only; no trailing path such as `/api`.
   - **Username / Password**: the LuciCorp account described in section 1.
   - **Sync interval**: minutes, 1–1440 (default 15).
4. Tap **Test connection**. It saves the settings and calls `/auth/me`; a toast with your username means login succeeded. Tap **Save** on its own if you only want to store the settings.

Credentials and session cookies are kept in Keystore-backed encrypted
preferences. The raw SMS body is never stored or sent — only the transaction
ID, amount, masked payer phone and expected reference. There are no default
credentials; create the account on the server first.

The app logs in by calling `GET /config` (for the readable CSRF cookie) then
`POST /auth/login` with `X-CSRF-Token`, keeps the `pharmacore_session` cookie,
and echoes CSRF on every POST. Sessions expire (default 8 hours) and the app
re-logs in automatically; keep the phone's clock accurate.

## 5. Endpoints the app uses

| Request | Purpose |
| --- | --- |
| `GET /config` | CSRF cookie before login (no auth required) |
| `POST /auth/login` | Session cookie + CSRF token |
| `GET /auth/me` | Connection test |
| `GET /payments/expected?status=PENDING&method=MOBILE_MONEY&limit=200&skip=N` | Paginated sync; rows include `sale_number` and live `outstanding_amount` |
| `POST /payments/verify` | `{transaction_id, amount, payer_phone_masked, expected_reference}` |

Verification replies are always HTTP 200: `status: "MATCHED"` (with `duplicate`,
`payment_id`, `payment_reference`, `payment_method`) or `status: "MISMATCH"`
(with a machine-readable `reason` and `detail`). Retrying the same transaction
ID is idempotent. Send the row's `outstanding_amount`, not the original sale
total. Treat `UNSUPPORTED_PAYMENT_METHOD` as terminal; other mismatches such as
`AMOUNT_MISMATCH`, `PAYER_MISMATCH`, `EXPECTED_PAYMENT_NOT_FOUND` and
`ALREADY_PAID` mean no ledger entry was written.

## 6. Troubleshooting

| Symptom | Likely cause | Fix |
| --- | --- | --- |
| Connection refused / timeout | API bound to localhost, wrong IP, firewall, phone on different Wi-Fi, AP isolation | Use `make docker-up-lan` or `--host 0.0.0.0`, open only port 8001 from your LAN, confirm both devices are on the same network |
| HTTP 400 `DisallowedHost` | LAN IP missing from `DJANGO_ALLOWED_HOSTS` | Add the exact IP/hostname used in the app and restart the API |
| HTTP 403 | CSRF/host origin not trusted, or wrong role | Add `http://<ip>:8001` to `CSRF_TRUSTED_ORIGINS`; use an admin/manager/cashier account |
| HTTP 401 | Wrong password, expired session, skewed phone clock | Re-save settings to clear the session; correct the phone's date/time |
| Login redirects to HTTPS | `SECURE_SSL_REDIRECT` enabled over plain HTTP | Use HTTPS, or set `SECURE_SSL_REDIRECT=0` for a trusted LAN |
| No expected payments appear | No pending MOBILE_MONEY rows, wrong branch/role, stale local list | Check Django admin; the app filters by `status=PENDING&method=MOBILE_MONEY` |
| `MISMATCH` / `ALREADY_PAID` | Sale already has a payment in the ledger | Do not create an expected payment for a fully paid sale |
| `MISMATCH` / `PAYER_MISMATCH` | Masked phone differs from the SMS | Use the same masking format (`0799***215`; `X`/`x` and `*` are normalised) |
| Sync stops after reboot | Foreground service killed or boot receiver disabled | Disable battery optimisation for the app and allow boot startup |
| Duplicate verification shown | Same M-Pesa transaction retried | Expected: the server returns `MATCHED` with `duplicate: true` and writes no second payment |

## 7. Security notes

- Plain HTTP is acceptable only on a trusted office LAN. Use a reverse proxy
  with a valid TLS certificate and an `https://...` base URL for remote access.
- Restrict port 8001 to the pharmacy subnet or the specific phone IPs; never
  expose it to the public internet without TLS and authentication in front.
- Use a dedicated verification account with the minimum role that can verify.
  Do not share the admin password with phone users.
- The app stores encrypted credentials locally; keep the phone locked and
  report a lost device so the account password can be rotated.
