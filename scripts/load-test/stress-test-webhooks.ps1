param(
    [string]$BaseUrl = "http://localhost:8080",
    [string]$WebhookSecret = "whsec_dev_billing_platform_secret_key",
    [int]$Count = 100
)

$eventId = "stress-" + [guid]::NewGuid().ToString("N").Substring(0, 12)
$invId = [guid]::NewGuid().ToString()
$subId = [guid]::NewGuid().ToString()

$body = "{`"webhookEventId`":`"$eventId`",`"eventType`":`"payment.succeeded`",`"invoiceId`":`"$invId`",`"subscriptionId`":`"$subId`",`"tenantId`":`"tenant-acme`",`"amountCents`":9900}"

$hmac = New-Object System.Security.Cryptography.HMACSHA256
$hmac.Key = [System.Text.Encoding]::UTF8.GetBytes($WebhookSecret)
$hashBytes = $hmac.ComputeHash([System.Text.Encoding]::UTF8.GetBytes($body))
$signature = "sha256=" + ([System.BitConverter]::ToString($hashBytes).Replace("-", "").ToLower())

$processed = 0
$duplicates = 0
$errors = 0

Write-Host "Firing $Count duplicate HMAC-signed webhooks ($eventId) -> $BaseUrl/api/webhooks/payment"

for ($i = 1; $i -le $Count; $i++) {
    try {
        $resp = Invoke-RestMethod -Uri "$BaseUrl/api/webhooks/payment" `
            -Method Post `
            -Body $body `
            -ContentType "application/json" `
            -Headers @{ "X-Webhook-Signature" = $signature }
        if ($resp.duplicate -eq $true) { $duplicates++ } else { $processed++ }
    } catch {
        $errors++
    }
}

Write-Host "Result -> Processed: $processed | Duplicate Ignored: $duplicates | Errors: $errors"
if ($processed -eq 1 -and $duplicates -eq ($Count - 1) -and $errors -eq 0) {
    Write-Host "PASS: Webhook handler is strictly idempotent!" -ForegroundColor Green
} else {
    Write-Host "FAIL: Unexpected duplicate handling counts." -ForegroundColor Red
}
