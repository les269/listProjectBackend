# 註冊「使用者登入時啟動後端」的工作排程器工作（取代原本的 WinSW Windows 服務）。
# 後端必須跑在使用者的登入 session，/api/open-file 開的 explorer 才看得到（服務在 Session 0，視窗不可見）。
# 不需要管理員權限，用要看到視窗的帳號執行：powershell -ExecutionPolicy Bypass -File scripts\register-logon-task.ps1
# 重複執行會覆蓋同名工作。檔案需保存為 UTF-8 with BOM，Windows PowerShell 5.1 才不會讀錯中文。

param(
    [string]$TaskName = 'listProjectBackend',
    [string]$DeployDir = 'C:\code\listProjectBackend-tomcat'
)

$ErrorActionPreference = 'Stop'
$user = "$env:USERDOMAIN\$env:USERNAME"

# javaw 不會開主控台視窗；%JAVA_HOME% 由工作排程器在執行時展開，升級 JDK 不用重註冊
$actionArgs = @{
    Execute          = '%JAVA_HOME%\bin\javaw.exe'
    Argument         = '-Xmx1024m -jar list-project-backend.jar --spring.profiles.active=prod --logging.file.name=logs/list-project-backend.log'
    WorkingDirectory = $DeployDir
}
$action = New-ScheduledTaskAction @actionArgs
$trigger = New-ScheduledTaskTrigger -AtLogOn -User $user
$principal = New-ScheduledTaskPrincipal -UserId $user -LogonType Interactive -RunLevel Limited

# ExecutionTimeLimit 預設 72 小時會強制結束，必須設為不限時
$settingsArgs = @{
    ExecutionTimeLimit         = [TimeSpan]::Zero
    AllowStartIfOnBatteries    = $true
    DontStopIfGoingOnBatteries = $true
    MultipleInstances          = 'IgnoreNew'
    RestartCount               = 3
    RestartInterval            = New-TimeSpan -Minutes 1
}
$settings = New-ScheduledTaskSettingsSet @settingsArgs

Register-ScheduledTask -TaskName $TaskName -Action $action -Trigger $trigger -Principal $principal -Settings $settings -Force | Out-Null
Write-Host "已註冊工作 '$TaskName'（$user 登入時啟動）。立即啟動：schtasks /run /tn $TaskName"
