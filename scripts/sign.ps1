param([switch]$Initialize)
$ErrorActionPreference = 'Stop'
$dir = Join-Path $env:LOCALAPPDATA 'HannunViewer\signing'
$key = Join-Path $dir 'release.p12'
$passwordFile = Join-Path $dir 'release.dpapi'
if ($Initialize) {
    if ((Test-Path $key) -or (Test-Path $passwordFile)) { throw 'Signing material already exists' }
    New-Item -Type Directory -Path $dir -Force | Out-Null
    $bytes = New-Object byte[] 32
    [Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($bytes)
    $env:APK_PASSWORD = [Convert]::ToBase64String($bytes)
    $env:APK_PASSWORD | ConvertTo-SecureString -AsPlainText -Force | ConvertFrom-SecureString | Set-Content $passwordFile
    $keytool = if ($env:JAVA_HOME) { Join-Path $env:JAVA_HOME 'bin\keytool.exe' } else { 'keytool.exe' }
    & $keytool -genkeypair -keystore $key -alias hannun -storetype PKCS12 -storepass:env APK_PASSWORD -keyalg RSA -keysize 3072 -validity 15000 -dname 'CN=Hannun Viewer, O=GGomgi'
    if ($LASTEXITCODE -ne 0) { throw 'keytool failed' }
    Remove-Item Env:APK_PASSWORD
    return
}
$secret = Get-Content $passwordFile | ConvertTo-SecureString
try {
    $env:APK_PASSWORD = [Net.NetworkCredential]::new('', $secret).Password
    $env:APK_KEYSTORE = $key
    node scripts/build.mjs
    if ($LASTEXITCODE -ne 0) { throw 'Build failed' }
} finally {
    Remove-Item Env:APK_PASSWORD -ErrorAction Ignore
    Remove-Item Env:APK_KEYSTORE -ErrorAction Ignore
}
