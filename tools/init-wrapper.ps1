# 备用脚本：仓库里没有二进制的 gradle-wrapper.jar。
# Android Studio 直接同步时通常会自动下载对应 Gradle 分发；若提示缺少 wrapper，
# 在项目根目录用 PowerShell 执行本脚本即可生成完整的 wrapper。
#
# 用法： powershell -ExecutionPolicy Bypass -File .\tools\init-wrapper.ps1

$ErrorActionPreference = 'Stop'
$version = '9.6.0'
$root = Split-Path -Parent $PSScriptRoot
$zip = Join-Path $env:TEMP "gradle-$version-bin.zip"
$dist = Join-Path $env:TEMP "gradle-$version"

if (-not (Test-Path $dist)) {
    Write-Host "下载 Gradle $version ..."
    $ProgressPreference = 'SilentlyContinue'
    Invoke-WebRequest "https://services.gradle.org/distributions/gradle-$version-bin.zip" -OutFile $zip
    Expand-Archive -Path $zip -DestinationPath $env:TEMP -Force
}

Push-Location $root
try {
    & (Join-Path $dist 'bin\gradle.bat') wrapper --gradle-version $version --distribution-type bin
    Write-Host 'gradle-wrapper.jar 已生成，可以在 Android Studio 中重新 Sync。'
}
finally {
    Pop-Location
}
