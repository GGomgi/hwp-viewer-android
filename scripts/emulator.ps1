$ErrorActionPreference='Stop'
$env:ANDROID_HOME=(Resolve-Path .tools/sdk).Path
$env:ANDROID_AVD_HOME="$pwd\.tools\avd"
$env:ANDROID_USER_HOME="$pwd\.tools\user"
$dir="$env:ANDROID_AVD_HOME\Reader.avd"
New-Item -Type Directory -Force $dir,$env:ANDROID_USER_HOME | Out-Null
@"
avd.ini.encoding=UTF-8
path=$dir
target=android-35
"@ | Set-Content "$env:ANDROID_AVD_HOME\Reader.ini" -Encoding ascii
@"
AvdId=Reader
abi.type=x86_64
hw.cpu.arch=x86_64
hw.cpu.ncore=4
hw.ramSize=3072
hw.gpu.enabled=yes
hw.gpu.mode=swiftshader_indirect
hw.lcd.width=1080
hw.lcd.height=2160
hw.lcd.density=420
hw.keyboard=yes
hw.mainKeys=no
disk.dataPartition.size=4G
image.sysdir.1=system-images\android-35\google_apis\x86_64\
tag.id=google_apis
tag.display=Google APIs
"@ | Set-Content "$dir\config.ini" -Encoding ascii
& "$env:ANDROID_HOME\platform-tools\adb.exe" start-server
Start-Process "$env:ANDROID_HOME\emulator\emulator.exe" -ArgumentList '-avd Reader -port 5584 -no-window -no-boot-anim -no-audio -no-snapshot -no-metrics -gpu swiftshader_indirect' -WindowStyle Hidden -RedirectStandardOutput "$pwd\.tools\emu.log" -RedirectStandardError "$pwd\.tools\emu.err"
Start-Sleep 4
Get-Content .tools/emu.log,.tools/emu.err -Tail 12
