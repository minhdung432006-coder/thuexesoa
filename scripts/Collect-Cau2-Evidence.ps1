#requires -Version 5.1
[CmdletBinding()]
param(
    [string]$UserName = "",
    [long]$CarId = 0,
    [ValidateRange(1,30)][int]$Days = 3,
    [switch]$Build,
    [switch]$Recreate
)
$ErrorActionPreference = 'Stop'
$ProjectRoot = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
$Stamp = Get-Date -Format 'yyyyMMdd-HHmmss'
$Evidence = Join-Path $ProjectRoot ("docs/evidence/runtime/" + $Stamp)
New-Item -ItemType Directory -Force -Path $Evidence | Out-Null
$Tests = New-Object 'System.Collections.Generic.List[object]'
$StoppedProvider = $false
$ReplicaWasRunning = $false
$Recreating = $false
$Token = $null
$FatalError = $null
function Save-Json([string]$Name, $Value) {
    $Value | ConvertTo-Json -Depth 25 | Set-Content -Encoding UTF8 -Path (Join-Path $Evidence $Name)
}
function Result([string]$Id,[string]$Name,[bool]$Passed,[string]$Detail) {
    $Tests.Add([pscustomobject]@{id=$Id;name=$Name;passed=$Passed;detail=$Detail;time=(Get-Date).ToString('o')})
    $label = if ($Passed) {'PASS'} else {'FAIL'}
    Write-Host ("[{0}] {1} {2}" -f $label,$Id,$Name)
    if (-not $Passed) { throw ("{0}: {1}" -f $Id,$Detail) }
}
function Native([string[]]$Arguments,[string]$LogName) {
    # Docker writes progress to stderr even on successful builds (Windows PowerShell 5.1).
    $previousPreference = $ErrorActionPreference
    try {
        $ErrorActionPreference = 'Continue'
        $lines = @(& docker @Arguments 2>&1)
        $code = $LASTEXITCODE
    } finally { $ErrorActionPreference = $previousPreference }
    $lines | ForEach-Object { $_.ToString() } | Set-Content -Encoding UTF8 -Path (Join-Path $Evidence $LogName)
    if ($code -ne 0) { throw ("docker {0} failed with exit {1}; see {2}" -f ($Arguments -join ' '),$code,$LogName) }
    return $lines
}
function Http([string]$Url,[string]$Method='GET',$Payload=$null,[string]$Bearer='') {
    $req = [System.Net.HttpWebRequest]::Create($Url)
    $req.Method=$Method; $req.Accept='application/json'; $req.Timeout=12000; $req.ReadWriteTimeout=12000
    $req.Proxy=$null
    if ($Bearer) { $req.Headers['Authorization']='Bearer '+$Bearer }
    if ($null -ne $Payload) {
        $req.ContentType='application/json; charset=utf-8'
        $bytes=[System.Text.Encoding]::UTF8.GetBytes(($Payload | ConvertTo-Json -Depth 12 -Compress))
        $req.ContentLength=$bytes.Length
        $stream=$req.GetRequestStream(); try { $stream.Write($bytes,0,$bytes.Length) } finally { $stream.Dispose() }
    }
    $response=$null
    try { $response=$req.GetResponse() }
    catch [System.Net.WebException] {
        if ($null -eq $_.Exception.Response) {
            return [pscustomobject]@{status=0;json=$null;body='';headers=@{};networkError=$_.Exception.Message}
        }
        $response=$_.Exception.Response
    }
    try {
        $reader=New-Object System.IO.StreamReader($response.GetResponseStream(),[System.Text.Encoding]::UTF8)
        try { $text=$reader.ReadToEnd() } finally { $reader.Dispose() }
        $data=$null; try { $data=ConvertFrom-Json -InputObject $text } catch {}
        $headers=@{}; foreach ($key in $response.Headers.AllKeys) { $headers[$key]=$response.Headers[$key] }
        return [pscustomobject]@{status=[int]$response.StatusCode;json=$data;body=$text;headers=$headers;networkError=$null}
    } finally { $response.Dispose() }
}
function Wait-Health([string]$Url,[int]$Seconds=240) {
    $until=(Get-Date).AddSeconds($Seconds)
    do {
        $r=Http $Url
        if ($r.status -eq 200 -and $r.json.status -eq 'UP') { return $r }
        Start-Sleep -Seconds 2
    } while ((Get-Date) -lt $until)
    throw ('Health timeout: '+$Url)
}
function Registry-Ready([int]$Seconds=90) {
    $until=(Get-Date).AddSeconds($Seconds)
    do {
        $r=Http 'http://localhost:8761/eureka/apps'
        if ($r.status -eq 200) {
            $up=@()
            foreach ($app in @($r.json.applications.application)) {
                foreach ($instance in @($app.instance)) { if ($instance.status -eq 'UP') { $up += $app.name; break } }
            }
            if ('AUTH-SERVICE' -in $up -and 'CARMANAGE-SERVICE' -in $up -and 'RENTAL-SERVICE' -in $up -and 'API-GATEWAY' -in $up) { return $r }
        }
        Start-Sleep -Seconds 2
    } while ((Get-Date) -lt $until)
    throw 'Registry did not contain three business services and API Gateway in UP state'
}
function Quote([long]$Id) { return Http ("http://localhost:8088/api/rentals/quote/{0}?days={1}" -f $Id,$Days) 'GET' $null $Token }
function Wait-Quote([long]$Id,[int]$Seconds=120) {
    $until=(Get-Date).AddSeconds($Seconds)
    do { $r=Quote $Id; if ($r.status -eq 200) { return $r }; Start-Sleep -Seconds 2 } while ((Get-Date) -lt $until)
    throw 'Quote did not recover after provider restart'
}
function Snapshot($Car) {
    return [ordered]@{id=$Car.id;name=$Car.name;brand=$Car.brand;seatCount=$Car.seatCount;pricePerDay=[decimal]$Car.pricePerDay;status=$Car.status;listingStatus=$Car.listingStatus;city=$Car.city;district=$Car.district;photoIds=@($Car.photoIds | Sort-Object)}
}
function Same-Car($Before,$After) {
    return (($Before | ConvertTo-Json -Depth 6 -Compress) -ceq ($After | ConvertTo-Json -Depth 6 -Compress))
}
Push-Location $ProjectRoot
try {
    Write-Host 'CAU 2 - THU MINH CHUNG TREN DOCKER THAT'
    Write-Host 'Hay dung mot xe AVAILABLE da duoc owner dang tren web truoc khi quay video.'
    $null=Native @('version') '01-docker-version.txt'
    $null=Native @('compose','version') '02-compose-version.txt'
    $needed=@('.env','.local/keys/public-key.pem','.local/keys/private-key.pem','.local/bootstrap-admin.properties')
    $missing=@($needed | Where-Object { -not (Test-Path (Join-Path $ProjectRoot $_)) })
    if ($missing.Count -gt 0) {
        $existingVolumes=@(& docker volume ls --filter 'label=com.docker.compose.project=ptpmhdv-kiemtra2' --format '{{.Name}}')
        if ($LASTEXITCODE -ne 0) { throw 'Khong kiem tra duoc Docker volumes; hay khoi dong Docker Desktop' }
        if ($existingVolumes.Count -gt 0) { throw 'Co du lieu cu nhung thieu cau hinh. Hay chep .env va .local tu thu muc du an cu; khong sinh mat khau moi.' }
        & (Join-Path $PSScriptRoot '00a_setup_local.cmd')
        if ($LASTEXITCODE -ne 0) { throw 'Setup failed; install JDK 21 and run scripts/00a_setup_local.cmd' }
    }
    $null=Native @('compose','config','--quiet') '03-compose-config.txt'
    $argsUp=@('compose','up','-d'); if ($Build) { $argsUp += '--build' }
    $null=Native $argsUp '04-compose-up.txt'
    foreach ($item in @(@('auth','http://localhost:8082/actuator/health'),@('car','http://localhost:8080/actuator/health'),@('rental','http://localhost:8081/actuator/health'),@('eureka','http://localhost:8761/actuator/health'),@('gateway','http://localhost:8088/actuator/health'))) {
        $r=Wait-Health $item[1]; Save-Json ('05-health-'+$item[0]+'.json') $r
    }
    $null=Native @('compose','ps','--format','json') '06-containers-before.json'
    Result 'OP01' 'Docker Compose va nam dich vu healthy' $true 'Captured compose startup, container list and health endpoints'
    $registry=Registry-Ready; Save-Json '07-eureka-before.json' $registry
    Result 'SD01' 'Ba dich vu nghiep vu va Gateway da dang ky vao Eureka' $true 'AUTH-SERVICE, CARMANAGE-SERVICE, RENTAL-SERVICE, API-GATEWAY are UP'
    $gatewayUntil=(Get-Date).AddSeconds(90)
    do {
        $gatewayProbe=Http 'http://localhost:8088/api/car-catalog'
        $authProbe=Http 'http://localhost:8088/api/auth/login' 'POST' @{}
        $rentalProbe=Http 'http://localhost:8088/api/availability'
        if ($gatewayProbe.status -eq 200 -and $authProbe.status -eq 400 -and $rentalProbe.status -eq 400) { break }; Start-Sleep -Seconds 2
    } while ((Get-Date) -lt $gatewayUntil)
    if ($gatewayProbe.status -ne 200 -or $authProbe.status -ne 400 -or $rentalProbe.status -ne 400) { throw 'Gateway chua tim duoc du ba dich vu; xem Eureka va doi dang ky lai' }
    if (-not $UserName) { $UserName=Read-Host 'Ten dang nhap CUSTOMER da tao tren web' }
    $secure=Read-Host 'Mat khau (khong ghi vao minh chung)' -AsSecureString
    $ptr=[Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
    try { $password=[Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) } finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    $login=Http 'http://localhost:8088/api/auth/login' 'POST' @{username=$UserName;password=$password}
    $password=$null; $secure=$null
    if ($login.status -ne 200 -or -not $login.json.accessToken) { throw 'Login failed; check the CUSTOMER username/password' }
    $Token=[string]$login.json.accessToken; $login=$null
    $profile=Http 'http://localhost:8088/api/auth/me' 'GET' $null $Token
    if ($profile.status -ne 200 -or $profile.json.role -ne 'CUSTOMER') { throw 'Use a CUSTOMER account for this recording' }
    $cars=Http 'http://localhost:8088/api/cars' 'GET' $null $Token
    if ($cars.status -ne 200) { throw 'Cannot read published cars' }
    if ($CarId -le 0) {
        @($cars.json | Where-Object { $_.published -and $_.status -eq 'AVAILABLE' }) | Select-Object id,name,brand,city,pricePerDay | Format-Table
        $CarId=[long](Read-Host 'Nhap ID xe can trinh dien')
    }
    $car=Http ("http://localhost:8088/api/cars/{0}" -f $CarId) 'GET' $null $Token
    if ($car.status -ne 200 -or -not $car.json.published -or $car.json.status -ne 'AVAILABLE') { throw 'Select a published AVAILABLE car' }
    $before=Snapshot $car.json; Save-Json '08-car-before.json' $before
    $quote=Wait-Quote $CarId; Save-Json '09-quote-success.json' $quote
    $instance=$quote.headers['X-CarManage-Instance']
    Result 'GW01' 'Bao gia di qua API Gateway' (-not [string]::IsNullOrWhiteSpace($quote.headers['X-Gateway-Instance'])) ('X-Gateway-Instance='+$quote.headers['X-Gateway-Instance'])
    $total=([decimal]$before.pricePerDay)*$Days
    Result 'IT01' 'Consumer goi Provider thanh cong theo Service ID' ($quote.status -eq 200 -and [decimal]$quote.json.totalPrice -eq $total -and -not [string]::IsNullOrWhiteSpace($instance)) ('HTTP 200; X-CarManage-Instance='+$instance)
    $invalid=Http ("http://localhost:8088/api/rentals/quote/{0}?days=0" -f $CarId) 'GET' $null $Token
    Save-Json '10-invalid-input.json' $invalid; Result 'IT02' 'Kiem tra dau vao days=0' ($invalid.status -eq 400) ('HTTP '+$invalid.status)
    $missingId=[long]2147483647
    for ($i=0;$i -lt 10;$i++) {
        $missing=Http ("http://localhost:8088/api/cars/{0}" -f $missingId) 'GET' $null $Token
        if ($missing.status -eq 404) { break }; $missingId++
    }
    if ($missing.status -ne 404) { throw 'Cannot choose a verified nonexistent car ID' }
    $missingQuote=Quote $missingId; Save-Json '11-provider-404.json' $missingQuote
    Result 'IT03' 'Provider 404 duoc Consumer xu ly' ($missingQuote.status -eq 404) ('HTTP '+$missingQuote.status)
    $replica=Native @('compose','--profile','balance','ps','--status','running','-q','carmanage-replica') '12-replica-before.txt'
    $ReplicaWasRunning=(@($replica | Where-Object { $_.ToString().Trim() }).Count -gt 0)
    Write-Host 'Se dung CarManage va moi replica de kiem tra loi ket noi. Khong dung database.'
    $StoppedProvider=$true
    $null=Native @('compose','--profile','balance','stop','carmanage-service','carmanage-replica') '13-provider-stop.txt'
    $until=(Get-Date).AddSeconds(90)
    do { $down=Quote $CarId; if ($down.status -in @(502,503,504)) { break }; Start-Sleep -Seconds 2 } while ((Get-Date) -lt $until)
    Save-Json '14-quote-provider-down.json' $down
    Result 'IT04' 'Loi tich hop khi Provider ngung hoat dong' ($down.status -in @(502,503,504)) ('HTTP '+$down.status+'; no successful quote was fabricated')
    $rentalHealth=Http 'http://localhost:8081/actuator/health'; Save-Json '15-rental-health-provider-down.json' $rentalHealth
    $carHealth=Http 'http://localhost:8080/actuator/health'; Save-Json '16-car-health-provider-down.json' $carHealth
    $null=Native @('compose','ps','--format','json') '17-containers-provider-down.json'
    $null=Native @('compose','logs','--no-color','--tail','200','rental-service') '18-rental-error.log'
    $null=Native @('compose','logs','--no-color','--tail','200','carmanage-service') '19-car-stop.log'
    Result 'OP02' 'Thu log it nhat hai dich vu va health khi su co' ($rentalHealth.status -eq 200 -and $carHealth.status -eq 0) 'Rental can be UP while the quote fails because its provider is stopped'
    $null=Native @('compose','start','carmanage-service') '20-provider-start.txt'
    $null=Wait-Health 'http://localhost:8080/actuator/health'
    if ($ReplicaWasRunning) { $null=Native @('compose','--profile','balance','start','carmanage-replica') '21-replica-start.txt' }
    $quoteRecovered=Wait-Quote $CarId; Save-Json '22-quote-recovered.json' $quoteRecovered
    $after=Http ("http://localhost:8088/api/cars/{0}" -f $CarId) 'GET' $null $Token
    $afterSnapshot=Snapshot $after.json; Save-Json '23-car-after-provider-restart.json' $afterSnapshot
    Result 'SD02' 'Consumer phuc hoi sau khi Provider khoi dong lai' ($quoteRecovered.status -eq 200) 'Real discovery recovers; no fixed provider URL is injected'
    Result 'OP03' 'Du lieu xe giu nguyen sau restart Provider' (Same-Car $before $afterSnapshot) 'Compared ID, name, brand, seats, price, status, city, district and photo IDs'
    $StoppedProvider=$false
    $null=Native @('compose','restart','car-db') '24-database-restart.txt'
    $null=Wait-Health 'http://localhost:8080/actuator/health' 180
    $quoteAfterDb=Wait-Quote $CarId
    $afterDb=Http ("http://localhost:8088/api/cars/{0}" -f $CarId) 'GET' $null $Token
    $dbSnapshot=Snapshot $afterDb.json; Save-Json '25-car-after-db-restart.json' $dbSnapshot; Save-Json '26-quote-after-db-restart.json' $quoteAfterDb
    Result 'OP04' 'Du lieu van giu sau restart container PostgreSQL' (Same-Car $before $dbSnapshot) 'PostgreSQL car_data volume is retained'
    if ($Recreate) {
        $Recreating=$true
        $null=Native @('compose','--profile','balance','down') '27-recreate-down-without-v.txt'
        $null=Native @('compose','up','-d') '28-recreate-up.txt'
        foreach ($port in @(8082,8080,8081,8761,8088)) { $null=Wait-Health ("http://localhost:{0}/actuator/health" -f $port) 240 }
        if ($ReplicaWasRunning) { $null=Native @('compose','--profile','balance','up','-d','carmanage-replica') '29-recreate-replica.txt' }
        $quoteRecreate=Wait-Quote $CarId
        $recreated=Http ("http://localhost:8088/api/cars/{0}" -f $CarId) 'GET' $null $Token
        $recreatedSnapshot=Snapshot $recreated.json; Save-Json '30-car-after-container-recreation.json' $recreatedSnapshot
        Result 'OP05' 'Du lieu van giu khi tao lai cac container khong xoa volume' (Same-Car $before $recreatedSnapshot) 'compose down was used WITHOUT -v; old token still validates against the retained public key'
    }
    $Recreating=$false
    $registryAfter=Registry-Ready; Save-Json '31-eureka-after.json' $registryAfter
    $null=Native @('compose','ps','--format','json') '32-containers-after.json'
    $null=Native @('volume','ls','--filter','label=com.docker.compose.project=ptpmhdv-kiemtra2','--format','{{.Name}}') '33-volume-names.txt'
    $null=Native @('compose','logs','--no-color','--tail','120','rental-service','carmanage-service') '34-final-services.log'
} catch {
    $FatalError=$_.Exception.Message
    Write-Host ('FAILED: '+$FatalError) -ForegroundColor Red
    if ($Tests.Count -eq 0 -or $Tests[$Tests.Count-1].passed) { $Tests.Add([pscustomobject]@{id='RUN';name='Execution';passed=$false;detail=$FatalError;time=(Get-Date).ToString('o')}) }
} finally {
    if ($Recreating) {
        try { $null=Native @('compose','up','-d') 'recovery-compose.txt' }
        catch { Write-Warning 'Chay docker compose up -d de khoi dong lai he thong.' }
    }
    if ($StoppedProvider) {
        Write-Host 'Dang co gang khoi dong lai Provider sau loi...' 
        try {
            $null=Native @('compose','start','carmanage-service') 'recovery-provider.txt'
            if ($ReplicaWasRunning) { $null=Native @('compose','--profile','balance','start','carmanage-replica') 'recovery-replica.txt' }
        } catch { Write-Warning 'Khong the tu khoi dong lai. Chay docker compose start carmanage-service' }
    }
    $Token=$null
    Save-Json 'results.json' @($Tests.ToArray())
    @($Tests.ToArray()) | Export-Csv -NoTypeInformation -Encoding UTF8 -Path (Join-Path $Evidence 'results.csv')
    $failed=@($Tests.ToArray() | Where-Object { -not $_.passed }).Count
    Save-Json 'run-summary.json' ([ordered]@{date=(Get-Date).ToString('o');passed=($failed -eq 0);failed=$failed;carId=$CarId;days=$Days;recreatedContainers=[bool]$Recreate;sourceVersion=(Get-Content (Join-Path $ProjectRoot 'docs/source-version.json') -Raw | ConvertFrom-Json);error=$FatalError;secretsRecorded=$false})
    $md=@('# Kết quả thu minh chứng Docker','','| Mã | Kiểm tra | Kết quả | Ghi nhận |','|---|---|---|---|')
    foreach ($test in $Tests) { $state=if($test.passed){'ĐẠT'}else{'LỖI'}; $md+=('| '+$test.id+' | '+$test.name+' | '+$state+' | '+($test.detail -replace '\|','/')+' |') }
    $md+=@('','Không lưu mật khẩu, JWT hoặc nội dung .env. Xem các file JSON/log cùng thư mục để kiểm chứng.','Ảnh màn hình và video do người trình bày tự ghi trên hệ thống thực tế.')
    $md | Set-Content -Encoding UTF8 -Path (Join-Path $Evidence 'RESULTS.md')
    Write-Host ('Minh chung da luu: '+$Evidence)
    Pop-Location
}
if ($FatalError) { exit 1 }
exit 0
