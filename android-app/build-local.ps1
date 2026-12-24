param(
    [string]$Task = "assembleDebug"
)
$ErrorActionPreference = "Stop"
$env:JAVA_HOME = "D:\Android\android-studio\jbr"
$env:ANDROID_HOME = "D:\Android\Sdk"
$env:ANDROID_SDK_ROOT = "D:\Android\Sdk"
$env:GRADLE_USER_HOME = "D:\Android\gradle-home"
$env:Path = "$env:JAVA_HOME\bin;$env:Path"

$gradleHome = "D:\Android\gradle-9.6.0"
$zipPath = "D:\Android\gradle-9.6.0-bin.zip"

if (-not (Test-Path "$gradleHome\bin\gradle.bat")) {
    New-Item -ItemType Directory -Force -Path $env:GRADLE_USER_HOME | Out-Null
    Write-Host "正在下载 Gradle 9.6.0 ..."
    & curl.exe -fL --retry 3 -o $zipPath "https://mirrors.cloud.tencent.com/gradle/gradle-9.6.0-bin.zip"
    if ($LASTEXITCODE -ne 0) {
        Write-Host "镜像下载失败，尝试官方源 ..."
        & curl.exe -fL --retry 3 -o $zipPath "https://services.gradle.org/distributions/gradle-9.6.0-bin.zip"
    }
    if ($LASTEXITCODE -ne 0) { throw "Gradle 下载失败，请检查网络" }
    Write-Host "正在解压 Gradle ..."
    Expand-Archive -LiteralPath $zipPath -DestinationPath "D:\Android" -Force
}

Set-Location "D:\Code\PangGuai-Lite\android-app"
$output = & "$gradleHome\bin\gradle.bat" $Task --console=plain 2>&1
$output | ForEach-Object {
    $line = "$_"
    if ($line -match '^e: |FAILED|BUILD |error:|FAILURE:') { Write-Host $line }
}
if ($LASTEXITCODE -ne 0) {
    Write-Host "`n===== 编译错误详情 =====" -ForegroundColor Red
    $output | Where-Object { "$_" -match '^e: |What went wrong|Execution failed|error:' } | ForEach-Object { Write-Host "$_" -ForegroundColor Yellow }
    exit $LASTEXITCODE
}
Write-Host "`n===== BUILD SUCCESSFUL =====" -ForegroundColor Green