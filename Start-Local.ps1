param([switch]$SetAdminPassword)
$ErrorActionPreference='Stop'
$w=(Resolve-Path "$PSScriptRoot/../../work").Path
$bin='C:/Program Files/MySQL/MySQL Server 8.0/bin'
$java='C:/Program Files/Java/jdk-22/bin/java.exe'
if(!(Test-Path "$w/qhkeys.xml")){throw 'Use the portable setup in README.md.'}
. "$w/qenv.ps1"
$url='http://127.0.0.1:8198'
try {
 if(!(Get-NetTCPConnection -LocalPort 33918 -State Listen -ErrorAction SilentlyContinue)){
  if(!(Test-Path "$dir/auto.cnf")){throw 'Restore the original MySQL data directory.'}
  Start-Process "$bin/mysqld.exe" -WindowStyle Hidden -ArgumentList ('--no-defaults "--datadir='+$dir+'" --port=33918 --bind-address=127.0.0.1 --mysqlx=OFF')
  Start-Sleep 7
 }
 if(!(Get-NetTCPConnection -LocalPort 8198 -State Listen -ErrorAction SilentlyContinue)){
  $p=Start-Process $java -WindowStyle Hidden -WorkingDirectory $PSScriptRoot -ArgumentList '-jar target/quickhelp-1.0.jar' -RedirectStandardOutput "$w/qh.log" -RedirectStandardError "$w/qherr.log" -PassThru
  $p.Id|Set-Content "$w/qhpid"
  for($i=0;$i -lt 160;$i++){
   if($p.HasExited){throw 'Startup failed. See work/qh.log.'}
   if(Select-String 'Started QuickHelp' "$w/qh.log" -Quiet){break}
   Start-Sleep 1
  }
 }
 $listener=Get-NetTCPConnection -LocalPort 8198 -State Listen
 $expected=[int](Get-Content "$w/qhpid")
 if($listener.OwningProcess -ne $expected -or (Get-Process -Id $expected).CommandLine -notlike '*-jar target/quickhelp-1.0.jar*'){throw 'Unexpected server on port 8198.'}
 Invoke-RestMethod "$url/api/services"|Out-Null
 if($SetAdminPassword){
  $new=Read-Host 'Choose a local admin password (14 to 72 characters)' -AsSecureString
  $plain=[Net.NetworkCredential]::new('',$new).Password
  if($plain.Length -lt 14 -or [Text.Encoding]::UTF8.GetByteCount($plain) -gt 72){throw 'Use at least 14 characters and at most 72 UTF-8 bytes.'}
  $headers=@{'X-Quick'='1'}
  Invoke-RestMethod "$url/api/auth/login" -MaximumRedirection 0 -Method Post -ContentType application/json -SessionVariable signed -Headers $headers -Body (@{email=$env:ADMIN_EMAIL;password=$env:ADMIN_PASSWORD}|ConvertTo-Json)|Out-Null
  Invoke-RestMethod "$url/api/password" -MaximumRedirection 0 -Method Post -ContentType application/json -WebSession $signed -Headers $headers -Body (@{current=$env:ADMIN_PASSWORD;replacement=$plain}|ConvertTo-Json)|Out-Null
  $secrets['ADMIN_PASSWORD']=$new
  $secrets|Export-Clixml $keys
  Write-Output "Admin login: $env:ADMIN_EMAIL"
 }
 Write-Output "$url/"
}finally{
 $env:ADMIN_PASSWORD=$null
 $env:DB_PASSWORD=$null
}
