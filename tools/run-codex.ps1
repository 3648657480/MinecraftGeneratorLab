# 调用 Codex CLI 的统一入口：先探代理，通了才调用。
#
# 用法：
#   pwsh -File tools\run-codex.ps1 -Worktree C:\Project-G1.1\build\moving-origin-perf -PromptFile C:\path\prompt.md
#   pwsh -File tools\run-codex.ps1 -Worktree ... -Prompt "..."  -Sandbox bypass
#
# 规则（2026-12-08 用户要求）：
#   - 代理 127.0.0.1:17891 不通 → 打印 proxy-down 并退出码 2，不调用模型；
#   - 通了 → 注入代理环境变量后调用 codex exec。

param(
    [Parameter(Mandatory = $true)][string]$Worktree,
    [string]$Prompt,
    [string]$PromptFile,
    [ValidateSet('workspace-write', 'bypass')][string]$Sandbox = 'bypass',
    [string]$LogName = "codex-$(Get-Date -Format yyyyMMdd-HHmmss).log"
)

$ErrorActionPreference = 'Stop'

$proxyUp = Test-NetConnection -ComputerName 127.0.0.1 -Port 17891 -InformationLevel Quiet -WarningAction SilentlyContinue
if (-not $proxyUp) {
    Write-Output 'proxy-down 127.0.0.1:17891'
    exit 2
}

if (-not $Prompt -and -not $PromptFile) { throw 'need -Prompt or -PromptFile' }
if ($PromptFile) { $Prompt = Get-Content -LiteralPath $PromptFile -Raw -Encoding UTF8 }

$exe = $null
foreach ($dir in @("$env:LOCALAPPDATA\OpenAI\Codex\bin", "$env:USERPROFILE\.codex\.sandbox-bin")) {
    if (Test-Path -LiteralPath $dir) {
        $candidate = Get-ChildItem -LiteralPath $dir -Recurse -Filter 'codex.exe' -ErrorAction SilentlyContinue |
            Sort-Object LastWriteTime -Descending | Select-Object -First 1
        if ($candidate) { $exe = $candidate.FullName; break }
    }
}
if (-not $exe) { throw 'codex.exe not found under LOCALAPPDATA\OpenAI\Codex\bin or USERPROFILE\.codex\.sandbox-bin' }

$env:HTTPS_PROXY = 'http://127.0.0.1:17891'
$env:HTTP_PROXY = $env:HTTPS_PROXY
$env:NO_PROXY = 'localhost,127.0.0.1,::1'

$log = Join-Path $env:TEMP "opencode\$LogName"
New-Item -ItemType Directory -Force (Split-Path $log) | Out-Null

$sandboxArgs = if ($Sandbox -eq 'bypass') { @('--dangerously-bypass-approvals-and-sandbox') } else { @('-s', 'workspace-write', '--skip-git-repo-check') }

Write-Output "codex-start exe=$exe worktree=$Worktree log=$log"
# The installed codex no longer accepts `-` for stdin prompts; pass it as an argument.
& $exe exec -C $Worktree @sandboxArgs $Prompt *> $log
$code = $LASTEXITCODE
Write-Output "codex-exit=$code log=$log size=$((Get-Item $log).Length)"
exit $code
