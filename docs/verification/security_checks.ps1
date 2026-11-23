<#
 ServiceFlow security checks (section 5.5 of the thesis).
 Run in PowerShell (Windows PowerShell 5.1 or PowerShell 7) while the system is running:
   docker compose up -d
   .\security_checks.ps1
 Optional: .\security_checks.ps1 -Base http://localhost:8081 -Direct http://localhost:8080
 The script only sends HTTP requests to your own local system. It creates a few test requests and one test customer.
 Results are printed and saved to security_results.txt and security_results.csv.
 PASS = the system behaved as required.  FAIL = a defect.  WARN = known limitation or recommendation.  INFO = for the report.
#>
param(
  [string]$Base = 'http://localhost:8081',
  [string]$Direct = 'http://localhost:8080',
  [string]$Password = 'Password123!'
)
$ErrorActionPreference = 'Stop'
$script:rows = New-Object System.Collections.ArrayList

function Call {
  param([string]$Method, [string]$Url, [string]$Token, $Body, [hashtable]$Headers, [string]$Raw)
  $h = @{}
  if ($Headers) { foreach ($k in $Headers.Keys) { $h[$k] = $Headers[$k] } }
  if ($Token) { $h['Authorization'] = "Bearer $Token" }
  $p = @{ Uri = $Url; Method = $Method; Headers = $h; UseBasicParsing = $true; TimeoutSec = 30 }
  if ($Raw) { $p['Body'] = [Text.Encoding]::UTF8.GetBytes($Raw); $p['ContentType'] = 'application/json' }
  elseif ($null -ne $Body) { $p['Body'] = [Text.Encoding]::UTF8.GetBytes(($Body | ConvertTo-Json -Depth 6 -Compress)); $p['ContentType'] = 'application/json' }
  try {
    $r = Invoke-WebRequest @p
    $content = $r.Content
    if ($content -is [byte[]]) { $content = [Text.Encoding]::UTF8.GetString($content) }
    return [pscustomobject]@{ Status = [int]$r.StatusCode; Body = [string]$content; Headers = $r.Headers }
  } catch {
    $resp = $_.Exception.Response
    if ($null -eq $resp) { throw }
    $text = ''
    try { $sr = New-Object IO.StreamReader($resp.GetResponseStream()); $text = $sr.ReadToEnd() } catch {}
    if (-not $text -and $_.ErrorDetails) { $text = [string]$_.ErrorDetails.Message }
    return [pscustomobject]@{ Status = [int]$resp.StatusCode; Body = $text; Headers = $resp.Headers }
  }
}

function Add-Result([string]$Id, [string]$Verdict, [string]$What, [string]$Detail) {
  [void]$script:rows.Add([pscustomobject]@{ Id = $Id; Verdict = $Verdict; Check = $What; Detail = $Detail })
  $color = switch ($Verdict) { 'PASS' { 'Green' } 'FAIL' { 'Red' } 'WARN' { 'Yellow' } default { 'Gray' } }
  Write-Host ("{0,-5} {1,-5} {2}  [{3}]" -f $Id, $Verdict, $What, $Detail) -ForegroundColor $color
}
function Expect-Status([string]$Id, [string]$What, $Resp, [int[]]$Allowed) {
  $ok = $Allowed -contains $Resp.Status
  $v = if ($ok) { 'PASS' } else { 'FAIL' }
  Add-Result $Id $v $What ("HTTP {0}, expected {1}" -f $Resp.Status, ($Allowed -join ' or '))
}

function B64Url([byte[]]$b) { [Convert]::ToBase64String($b).TrimEnd('=').Replace('+', '-').Replace('/', '_') }
function FromB64Url([string]$s) {
  $s = $s.Replace('-', '+').Replace('_', '/')
  switch ($s.Length % 4) { 2 { $s += '==' } 3 { $s += '=' } }
  [Convert]::FromBase64String($s)
}
function Make-Jwt([string]$PayloadJson, [string]$Secret, [string]$Alg = 'HS256') {
  $hdr = '{"alg":"' + $Alg + '","typ":"JWT"}'
  $unsigned = (B64Url ([Text.Encoding]::UTF8.GetBytes($hdr))) + '.' + (B64Url ([Text.Encoding]::UTF8.GetBytes($PayloadJson)))
  if ($Alg -eq 'none') { return $unsigned + '.' }
  $hmac = New-Object Security.Cryptography.HMACSHA256
  $hmac.Key = [Text.Encoding]::UTF8.GetBytes($Secret)
  return $unsigned + '.' + (B64Url ($hmac.ComputeHash([Text.Encoding]::ASCII.GetBytes($unsigned))))
}
function Login([string]$Email, [string]$Pw = $Password) {
  $r = Call 'POST' "$Base/api/auth/login" $null @{ email = $Email; password = $Pw }
  if ($r.Status -ne 200) { throw "Login of $Email failed: HTTP $($r.Status) $($r.Body)" }
  return ($r.Body | ConvertFrom-Json).token
}
function Newest-RequestBody([int]$ServiceTypeId, [string]$Description) {
  return @{ serviceTypeId = $ServiceTypeId; description = $Description; addressLine = 'Security test street 1'; city = 'Siauliai';
            latitude = 55.93; longitude = 23.31; urgency = 'NORMAL' }
}

Write-Host "ServiceFlow security checks, $(Get-Date -Format 'yyyy-MM-dd HH:mm')" -ForegroundColor Cyan
Write-Host "Base $Base, direct backend $Direct`n"

# ---- preparation --------------------------------------------------------------------------------------------
$cust = Login 'customer@serviceflow.test'
$disp = Login 'dispatcher@serviceflow.test'
$tech = Login 'technician@serviceflow.test'
$adm  = Login 'admin@serviceflow.test'
$types = (Call 'GET' "$Base/api/service-types" $cust).Body | ConvertFrom-Json
$typeId = $types[0].id
$adminId = ((Call 'GET' "$Base/api/me" $adm).Body | ConvertFrom-Json).id
$custMe = Call 'GET' "$Base/api/me" $cust

# ---- A. authentication and token handling -----------------------------------------------------------------
Write-Host '--- A. Authentication and tokens' -ForegroundColor Cyan
Expect-Status 'A1' 'Protected endpoint without a token is refused' (Call 'GET' "$Base/api/requests/mine") @(401)
Expect-Status 'A2' 'Garbage token is refused' (Call 'GET' "$Base/api/requests/mine" 'not.a.token') @(401)

$parts = $cust.Split('.')
$payload = [Text.Encoding]::UTF8.GetString((FromB64Url $parts[1]))
$tamperedPayload = $payload.Replace('"CUSTOMER"', '"ADMIN"')
$tampered = $parts[0] + '.' + (B64Url ([Text.Encoding]::UTF8.GetBytes($tamperedPayload))) + '.' + $parts[2]
Expect-Status 'A3' 'Token with the role changed to ADMIN (old signature) is refused' (Call 'GET' "$Base/api/admin/users" $tampered) @(401)

$now = [int][DateTimeOffset]::UtcNow.ToUnixTimeSeconds()
$adminClaims = '{"sub":"' + $adminId + '","email":"admin@serviceflow.test","roles":["ADMIN"],"iat":' + $now + ',"exp":' + ($now + 3600) + '}'
Expect-Status 'A4' 'Token signed with a random wrong secret is refused' (Call 'GET' "$Base/api/admin/users" (Make-Jwt $adminClaims 'this-is-a-completely-different-secret-0123456789')) @(401)
Expect-Status 'A5' 'Token with algorithm "none" is refused' (Call 'GET' "$Base/api/admin/users" (Make-Jwt $adminClaims '' 'none')) @(401)

$expiredClaims = '{"sub":"' + $adminId + '","email":"admin@serviceflow.test","roles":["ADMIN"],"iat":' + ($now - 7200) + ',"exp":' + ($now - 3600) + '}'
$defaultSecret = 'dev-only-secret-change-me-it-must-be-32-bytes-or-longer'
Expect-Status 'A6' 'Expired token is refused (even if signed correctly)' (Call 'GET' "$Base/api/admin/users" (Make-Jwt $expiredClaims $defaultSecret)) @(401)

$forged = Call 'GET' "$Base/api/admin/users" (Make-Jwt $adminClaims $defaultSecret)
if ($forged.Status -eq 200) {
  Add-Result 'A7' 'WARN' 'Token signed with the PUBLIC default secret from docker-compose.yml is ACCEPTED' 'HTTP 200: JWT_SECRET must be set to a private value outside the demo (known limitation of the demo configuration)'
} else {
  Add-Result 'A7' 'PASS' 'Token signed with the public default secret is refused (a private JWT_SECRET is in use)' ("HTTP {0}" -f $forged.Status)
}

$bad = @()
1..15 | ForEach-Object { $bad += (Call 'POST' "$Base/api/auth/login" $null @{ email = 'customer@serviceflow.test'; password = "wrong-$_" }).Status }
$locked = ($bad | Where-Object { $_ -eq 429 -or $_ -eq 423 }).Count
if ($locked -gt 0) { Add-Result 'A8' 'PASS' '15 wrong passwords in a row are throttled' ("statuses: " + (($bad | Sort-Object -Unique) -join ',')) }
else { Add-Result 'A8' 'WARN' '15 wrong passwords in a row are not throttled (no lockout or rate limit)' ("all answers HTTP " + (($bad | Sort-Object -Unique) -join ',') + '; listed as a limitation and future work') }
$okAfter = (Call 'POST' "$Base/api/auth/login" $null @{ email = 'customer@serviceflow.test'; password = $Password }).Status
Add-Result 'A9' 'INFO' 'Login with the correct password after the failed attempts' ("HTTP $okAfter")

$email = 'sec-test-' + (Get-Random -Maximum 99999999) + '@serviceflow.test'
$reg = Call 'POST' "$Base/api/auth/register" $null @{ email = $email; password = $Password; fullName = 'Security Test'; role = 'ADMIN' }
$regRole = ''
try { $regRole = ($reg.Body | ConvertFrom-Json).user.role } catch {}
if ($reg.Status -eq 201 -and $regRole -eq 'CUSTOMER') { Add-Result 'A10' 'PASS' 'Self-registration cannot create a privileged account (role=ADMIN in the body is ignored)' 'new account has role CUSTOMER' }
else { Add-Result 'A10' 'FAIL' 'Self-registration with role=ADMIN in the body' ("HTTP {0}, role '{1}'" -f $reg.Status, $regRole) }
Expect-Status 'A11' 'Weak password is rejected at registration' (Call 'POST' "$Base/api/auth/register" $null @{ email = 'weak-' + $email; password = '123'; fullName = 'Weak' }) @(400)
$custB = ($reg.Body | ConvertFrom-Json).token

# ---- B. authorization by roles ------------------------------------------------------------------------------
Write-Host "`n--- B. Roles" -ForegroundColor Cyan
Expect-Status 'B1' 'Customer cannot read the dispatcher queue' (Call 'GET' "$Base/api/requests" $cust) @(403)
Expect-Status 'B2' 'Customer cannot run planning' (Call 'POST' "$Base/api/planning/run" $cust @{}) @(403)
Expect-Status 'B3' 'Customer cannot open the KPI report' (Call 'GET' "$Base/api/kpi" $cust) @(403)
Expect-Status 'B4' 'Customer cannot list users (admin area)' (Call 'GET' "$Base/api/admin/users" $cust) @(403)
Expect-Status 'B5' 'Customer cannot change spare parts (valid body)' (Call 'PUT' "$Base/api/spare-parts/1" $cust @{ name = 'Hacked'; minStock = 0 }) @(403)
$b5b = Call 'PUT' "$Base/api/spare-parts/1" $cust @{}
Add-Result 'B5b' 'INFO' 'Customer sends an INVALID body to a method-protected endpoint' ("HTTP {0}: the body is validated before the role check, nothing is changed" -f $b5b.Status)
Expect-Status 'B6' 'Customer cannot start a work order' (Call 'POST' "$Base/api/work-orders/1/start" $cust) @(403)
Expect-Status 'B7' 'Dispatcher cannot use the admin area' (Call 'GET' "$Base/api/admin/users" $disp) @(403)
Expect-Status 'B8' 'Dispatcher cannot create service types (admin only)' (Call 'POST' "$Base/api/admin/service-types" $disp @{}) @(403)
Expect-Status 'B9' 'Technician cannot create a request' (Call 'POST' "$Base/api/requests" $tech (Newest-RequestBody $typeId 'x')) @(403)
Expect-Status 'B10' 'Technician cannot read the dispatcher queue' (Call 'GET' "$Base/api/requests" $tech) @(403)
Expect-Status 'B11' 'Technician cannot run planning' (Call 'POST' "$Base/api/planning/run" $tech @{}) @(403)
Expect-Status 'B12' 'Administrator can list users (positive control)' (Call 'GET' "$Base/api/admin/users" $adm) @(200)

$mine = Call 'POST' "$Base/api/requests" $cust (Newest-RequestBody $typeId 'Ownership test request')
$myId = ($mine.Body | ConvertFrom-Json).id
Add-Result 'B13' 'INFO' 'Customer A created a request for the ownership checks' ("HTTP {0}, id {1}" -f $mine.Status, $myId)
Expect-Status 'B14' 'Customer B cannot read the request of customer A' (Call 'GET' "$Base/api/requests/$myId" $custB) @(403, 404)
Expect-Status 'B15' 'Customer B cannot cancel the request of customer A' (Call 'POST' "$Base/api/requests/$myId/cancel" $custB @{}) @(403, 404)
Expect-Status 'B16' 'Customer A can read own request (positive control)' (Call 'GET' "$Base/api/requests/$myId" $cust) @(200)
$listB = (Call 'GET' "$Base/api/requests/mine" $custB).Body
if ($listB -notmatch ('"id":\s*' + $myId + '[,}]')) { Add-Result 'B17' 'PASS' 'The list of customer B does not contain the request of customer A' '' }
else { Add-Result 'B17' 'FAIL' 'The list of customer B contains the request of customer A' '' }

# ---- C. input handling --------------------------------------------------------------------------------------
Write-Host "`n--- C. Input handling" -ForegroundColor Cyan
$sqli = @("Robert'); DROP TABLE app_user;--", "' OR '1'='1")
$login = Call 'POST' "$Base/api/auth/login" $null @{ email = "' OR '1'='1"; password = "' OR '1'='1" }
Expect-Status 'C1' 'SQL injection in the login form does not log in' $login @(400, 401)
$sq = Call 'POST' "$Base/api/requests" $cust (Newest-RequestBody $typeId $sqli[0])
$sqId = ($sq.Body | ConvertFrom-Json).id
$back = ($sq.Body | ConvertFrom-Json).description
if ($sq.Status -eq 201 -and $back -eq $sqli[0]) { Add-Result 'C2' 'PASS' 'SQL text in a free-text field is stored as plain data (parameterized queries)' 'returned unchanged' }
else { Add-Result 'C2' 'FAIL' 'SQL text in a free-text field' ("HTTP {0}" -f $sq.Status) }
$still = Call 'GET' "$Base/api/requests/mine" $cust
$stillLogin = Call 'POST' "$Base/api/auth/login" $null @{ email = 'customer@serviceflow.test'; password = $Password }
if ($still.Status -eq 200 -and $stillLogin.Status -eq 200) { Add-Result 'C3' 'PASS' 'Tables are intact after the injection attempt (listing and login still work)' '' }
else { Add-Result 'C3' 'FAIL' 'Tables are intact after the injection attempt' ("{0}/{1}" -f $still.Status, $stillLogin.Status) }

$xss = '<script>alert(1)</script><img src=x onerror=alert(1)>'
$xr = Call 'POST' "$Base/api/requests" $cust (Newest-RequestBody $typeId $xss)
$ct = [string]$xr.Headers['Content-Type']
if ($xr.Status -eq 201 -and $ct -like 'application/json*') { Add-Result 'C4' 'PASS' 'HTML in a free-text field is returned as JSON text, not as a page (the React interface escapes it)' ("Content-Type: $ct") }
else { Add-Result 'C4' 'FAIL' 'HTML in a free-text field' ("HTTP {0}, Content-Type {1}" -f $xr.Status, $ct) }

$long = 'x' * 2001
Expect-Status 'C5' 'Too long description (2001 characters) is rejected' (Call 'POST' "$Base/api/requests" $cust (Newest-RequestBody $typeId $long)) @(400)
$badUrg = Newest-RequestBody $typeId 'bad urgency'; $badUrg['urgency'] = 'SUPER'
Expect-Status 'C6' 'Unknown urgency value is rejected' (Call 'POST' "$Base/api/requests" $cust $badUrg) @(400)
Expect-Status 'C7' 'Missing required fields are rejected' (Call 'POST' "$Base/api/requests" $cust @{ description = 'only a description' }) @(400)
$mal = Call 'POST' "$Base/api/requests" $cust $null @{} '{ this is not json'
Expect-Status 'C8' 'Malformed JSON is rejected' $mal @(400)
$nf = Call 'GET' "$Base/api/requests/999999999" $cust
Expect-Status 'C9' 'Unknown request id gives 404' $nf @(404)
$leak = $mal.Body + $nf.Body + (Call 'GET' "$Base/api/no-such-endpoint" $cust).Body
if ($leak -match 'Exception|at lt\.vu|org\.springframework|\.java:') { Add-Result 'C10' 'FAIL' 'Error answers contain internal details (stack trace or class names)' '' }
else { Add-Result 'C10' 'PASS' 'Error answers contain no stack trace or class names' ("example: " + $nf.Body.Substring(0, [Math]::Min(120, $nf.Body.Length))) }
if ($custMe.Body -match '(?i)password') { Add-Result 'C11' 'FAIL' 'The profile response contains the password hash' '' } else { Add-Result 'C11' 'PASS' 'The profile response contains no password or hash' '' }

# ---- D. configuration of the server -------------------------------------------------------------------------
Write-Host "`n--- D. Server configuration" -ForegroundColor Cyan
foreach ($path in @('/actuator/env', '/actuator/beans', '/actuator/heapdump', '/actuator/metrics')) {
  $a = Call 'GET' "$Direct$path"
  $v = if ($a.Status -eq 200) { 'FAIL' } else { 'PASS' }
  Add-Result 'D1' $v "Management endpoint $path is not public" ("HTTP {0}" -f $a.Status)
}
$health = Call 'GET' "$Direct/actuator/health"
Add-Result 'D2' 'INFO' 'Health endpoint (intended to be public)' ("HTTP {0}, {1}" -f $health.Status, $health.Body)

$cors = Call 'OPTIONS' "$Direct/api/auth/login" $null $null @{ Origin = 'http://evil.example'; 'Access-Control-Request-Method' = 'POST' }
$acao = [string]$cors.Headers['Access-Control-Allow-Origin']
if ([string]::IsNullOrEmpty($acao)) { Add-Result 'D3' 'PASS' 'A foreign origin gets no CORS permission' ("HTTP {0}" -f $cors.Status) }
else { Add-Result 'D3' 'FAIL' 'A foreign origin gets CORS permission' "Access-Control-Allow-Origin: $acao" }

$page = Call 'GET' "$Base/"
foreach ($hn in @('X-Content-Type-Options', 'X-Frame-Options', 'Content-Security-Policy', 'Strict-Transport-Security')) {
  $val = [string]$page.Headers[$hn]
  if ($val) { Add-Result 'D4' 'PASS' "Header $hn is sent by the web server" $val }
  else { Add-Result 'D4' 'WARN' "Header $hn is not sent by the web server (nginx)" 'hardening for production: add it in nginx.conf; Strict-Transport-Security only makes sense with HTTPS' }
}
$apiHdr = Call 'GET' "$Base/api/me" $cust
Add-Result 'D5' 'INFO' 'Headers of an API answer' ("X-Content-Type-Options='{0}', Cache-Control='{1}'" -f [string]$apiHdr.Headers['X-Content-Type-Options'], [string]$apiHdr.Headers['Cache-Control'])
Add-Result 'D6' 'WARN' 'The demo runs over HTTP, so passwords and tokens are not encrypted in transit' 'TLS ends at the reverse proxy in the production design (section 3.6), it is not enabled in the demo'

# ---- summary -------------------------------------------------------------------------------------------------
Write-Host ''
$pass = @($rows | Where-Object Verdict -eq 'PASS').Count
$fail = @($rows | Where-Object Verdict -eq 'FAIL').Count
$warn = @($rows | Where-Object Verdict -eq 'WARN').Count
$summary = "Checks: PASS $pass, FAIL $fail, WARN $warn (INFO lines are for the report)."
Write-Host $summary -ForegroundColor Cyan
$out = Join-Path (Get-Location) 'security_results.txt'
($rows | Format-Table -AutoSize -Wrap | Out-String -Width 220) + "`n" + $summary | Set-Content -Path $out -Encoding UTF8
$rows | Export-Csv -Path (Join-Path (Get-Location) 'security_results.csv') -NoTypeInformation -Encoding UTF8
Write-Host "Saved: $out and security_results.csv"
