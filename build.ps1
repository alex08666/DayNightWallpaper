$ErrorActionPreference = 'Stop'
$src = $PSScriptRoot
Set-Location (Split-Path -Parent $src)
function Run($exe, [string[]]$argv) {
    & $exe @argv
    if ($LASTEXITCODE -ne 0) { throw "$exe exited with code $LASTEXITCODE" }
}
$env:JAVA_HOME = (Get-ChildItem .build -Directory -Filter 'jdk-*' | Select-Object -First 1).FullName
$env:Path = "$env:JAVA_HOME\bin;$env:Path"
$android = (Resolve-Path .build/android-35/android.jar).Path
$tools = (Resolve-Path .build/android-15).Path
$resources = Join-Path $src 'res'
$sourceDir = Join-Path $src 'src'
if (-not (Test-Path $resources)) {
    $resources = (New-Item -ItemType Directory -Force .build/flat-res).FullName
    New-Item -ItemType Directory -Force "$resources/drawable" | Out-Null
    Copy-Item "$src/ic_wallpaper.xml" "$resources/drawable/"
    $sourceDir = $src
}
$out = (New-Item -ItemType Directory -Force .build/out).FullName
$dist = (New-Item -ItemType Directory -Force dist).FullName
foreach ($dir in 'generated','classes','dex') { New-Item -ItemType Directory -Force "$out/$dir" | Out-Null }
Run "$tools/aapt2.exe" @('compile','--dir',$resources,'-o',"$out/res.zip")
Run "$tools/aapt2.exe" @('link','-I',$android,'--manifest',"$src/AndroidManifest.xml",'--java',"$out/generated",'-o',"$out/unsigned.apk", "$out/res.zip")
$sources = @(Get-ChildItem $sourceDir,"$out/generated" -Recurse -Filter '*.java' | ForEach-Object FullName)
Run "$env:JAVA_HOME/bin/javac.exe" (@('-encoding','UTF-8','--release','8','-classpath',$android,'-d',"$out/classes") + $sources)
Run "$env:JAVA_HOME/bin/jar.exe" @('--create','--file',"$out/classes.jar",'-C',"$out/classes",'.')
Run "$tools/d8.bat" @('--release','--min-api','29','--lib',$android,'--output',"$out/dex","$out/classes.jar")
Run "$env:JAVA_HOME/bin/jar.exe" @('--update','--file',"$out/unsigned.apk",'-C',"$out/dex",'classes.dex')
Run "$tools/zipalign.exe" @('-f','4',"$out/unsigned.apk","$out/aligned.apk")
$keystore = Join-Path (Resolve-Path .build).Path 'wallpaper-test.p12'
if (-not (Test-Path $keystore)) {
    $env:WALLPAPER_KEY_PASS = [Guid]::NewGuid().ToString('N') + [Guid]::NewGuid().ToString('N')
    Set-Content -Encoding ascii -Path .build/wallpaper-key.pass -Value $env:WALLPAPER_KEY_PASS
    Run "$env:JAVA_HOME/bin/keytool.exe" @('-genkeypair','-keystore',$keystore,'-storetype','PKCS12','-storepass:env','WALLPAPER_KEY_PASS','-alias','wallpaper-test','-keyalg','RSA','-keysize','2048','-validity','10000','-dname','CN=Day Night Wallpaper Test Build')
} else { $env:WALLPAPER_KEY_PASS = (Get-Content -Raw .build/wallpaper-key.pass).Trim() }
$apk = "$dist/DayNightWallpaper-0.1.0.apk"
Run "$tools/apksigner.bat" @('sign','--ks',$keystore,'--ks-key-alias','wallpaper-test','--ks-pass','env:WALLPAPER_KEY_PASS','--v4-signing-enabled','false','--out',$apk,"$out/aligned.apk")
Remove-Item Env:WALLPAPER_KEY_PASS -ErrorAction SilentlyContinue
Run "$tools/apksigner.bat" @('verify','--verbose','--print-certs',$apk)
Run "$tools/zipalign.exe" @('-c','4',$apk)
Run "$tools/aapt.exe" @('dump','badging',$apk)
Get-FileHash -Algorithm SHA256 $apk
