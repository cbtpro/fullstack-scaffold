# Requires PowerShell 5.1+; runs natively without Bash.
[CmdletBinding()]
param(
    [Parameter(Mandatory)][string]$Name,
    [Parameter(Mandatory)][string]$Package,
    [Parameter(Mandatory)][string]$Output,
    [ValidateSet('react', 'vue', 'none')][string]$Frontend = 'react',
    [ValidateSet('auth', 'captcha', 'id', 'storage')][string[]]$Modules = @(),
    [string]$StarterVersion = '',
    [string]$StarterRepository = ''
)
$ErrorActionPreference = 'Stop'
$root = (Resolve-Path -LiteralPath (Join-Path $PSScriptRoot '..')).ProviderPath
$templates = Join-Path $PSScriptRoot 'templates'
$Frontend = $Frontend.ToLowerInvariant()
$selected = @($Modules | ForEach-Object { $_.ToLowerInvariant() })
if ($Frontend -ne 'none') { $selected += 'frontend' }

if ($Name -cnotmatch '^[a-z][a-z0-9]*(-[a-z0-9]+)*\z' -or $Name.Length -gt 60) {
    throw 'Project name must be lowercase kebab-case, up to 60 characters.'
}
if ($Package -cnotmatch '^[a-z][a-z0-9_]*(\.[a-z][a-z0-9_]*)+\z' -or
    $Package -cmatch '^(com\.scaffold(\.|$)|java\.|javax\.)') {
    throw 'Specify a valid Java package outside reserved namespaces.'
}
$keywords = 'abstract assert boolean break byte case catch char class const continue default do double else enum extends final finally float for goto if implements import instanceof int interface long native new package private protected public return short static strictfp super switch synchronized this throw throws transient try void volatile while true false null' -split ' '
foreach ($part in $Package.Split('.')) {
    if ($keywords -contains $part) { throw "Java package contains a keyword: $part" }
}
$dest = $ExecutionContext.SessionState.Path.GetUnresolvedProviderPathFromPSPath($Output)
$dest = [IO.Path]::GetFullPath($dest)
$separator = [IO.Path]::DirectorySeparatorChar
if ($dest.TrimEnd($separator).Equals($root, [StringComparison]::OrdinalIgnoreCase) -or
    $dest.StartsWith($root + $separator, [StringComparison]::OrdinalIgnoreCase)) {
    throw 'Output must be outside the scaffold repository.'
}
$parent = Split-Path -Parent $dest
if (-not (Test-Path -LiteralPath $parent -PathType Container)) { throw 'Output parent does not exist.' }
if (Test-Path -LiteralPath $dest) { throw 'Output already exists.' }
[xml]$sourcePom = Get-Content -LiteralPath (Join-Path $root 'backend/pom.xml') -Raw
$version = [string]$sourcePom.project.version
if ($version -cnotmatch '^[A-Za-z0-9._-]+\z') { throw 'Unable to read the parent POM version.' }
if ($StarterVersion) {
    if ($StarterVersion -cnotmatch "^(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)\z") { throw "Starter version must be an X.Y.Z release." }
    $version = $StarterVersion
    $selected += "versioned"
}

if ($StarterRepository) {
    if (-not $StarterVersion) { throw "A repository URL requires StarterVersion." }
    if ($StarterRepository -cnotmatch "^(https://|file:///)[A-Za-z0-9._~:/%+-]+\z") {
        throw "Use an HTTPS or file repository URL (encode spaces as %20)."
    }
    $selected += "repository"
}
$utf8 = New-Object Text.UTF8Encoding($false)
function Write-File([string]$Target, [string]$Content) {
    [void][IO.Directory]::CreateDirectory((Split-Path -Parent $Target))
    [IO.File]::WriteAllText($Target, $Content, $utf8)
}

function Render([string]$Template, [string]$Target) {
    $lines = foreach ($line in [IO.File]::ReadAllLines((Join-Path $templates $Template))) {
        if ($line -cmatch '^@(!?)(auth|captcha|id|storage|frontend|versioned|repository)@(.*)$') {
            $negated = $Matches[1] -eq '!'
            if (($selected -contains $Matches[2]) -eq $negated) { continue }
            $line = $Matches[3]
        }
        $line.Replace('__NAME__', $Name).Replace('__PACKAGE__', $Package).Replace('__VERSION__', $version).Replace('__FRONTEND__', $Frontend).Replace('__REPOSITORY__', $StarterRepository)
    }
    Write-File $Target (($lines -join "`n") + "`n")
}

function Copy-Module([string]$Module) {
    $source = Join-Path $root "backend/$Module"
    $target = Join-Path $dest "backend/$Module"
    [void][IO.Directory]::CreateDirectory($target)
    Copy-Item -LiteralPath (Join-Path $source 'pom.xml') -Destination $target
    Get-ChildItem -LiteralPath (Join-Path $source 'src/main') -File -Recurse -Force |
        Where-Object { $_.Name -notlike '._*' -and $_.Name -ne '.DS_Store' } |
        ForEach-Object {
            $path = Join-Path $target $_.FullName.Substring($source.Length + 1)
            [void][IO.Directory]::CreateDirectory((Split-Path -Parent $path))
            Copy-Item -LiteralPath $_.FullName -Destination $path
        }
}

[void](New-Item -ItemType Directory -Path $dest)
try {
    if ($StarterVersion) { Render 'reactor.xml' (Join-Path $dest 'backend/pom.xml') }
    else { Render 'parent.xml' (Join-Path $dest 'backend/pom.xml') }
    Render 'app.xml' (Join-Path $dest 'backend/app/pom.xml')
    $java = Join-Path $dest ('backend/app/src/main/java/' + $Package.Replace('.', '/'))
    Render 'Application.java.template' (Join-Path $java 'Application.java')
    Render 'RecordsController.java.template' (Join-Path $java 'RecordsController.java')
    Render 'application.yml.template' (Join-Path $dest 'backend/app/src/main/resources/application.yml')
    if ($selected -contains 'captcha') { Render 'CaptchaController.java.template' (Join-Path $java 'CaptchaController.java') }
    if (-not $StarterVersion) {
        Copy-Module 'common'
        foreach ($module in @('auth', 'captcha', 'id', 'storage')) {
            if ($selected -contains $module) { Copy-Module "$module-starter" }
        }
    }
    if ($Frontend -ne 'none') {
        $web = Join-Path $dest 'frontend'
        Render "$Frontend-package.json" (Join-Path $web 'package.json')
        $lock = [IO.File]::ReadAllText((Join-Path $templates "$Frontend-package-lock.json"))
        Write-File (Join-Path $web 'package-lock.json') ($lock.Replace('"' + "starter-$Frontend" + '"', '"' + "$Name-web" + '"'))
        Render "$Frontend-index.html" (Join-Path $web 'index.html')
        Copy-Item -LiteralPath (Join-Path $templates "$Frontend-vite.js") -Destination (Join-Path $web 'vite.config.js')
        Render 'records.js.template' (Join-Path $web 'src/records.js')
        if ($Frontend -eq 'react') {
            Copy-Item -LiteralPath (Join-Path $templates 'react.jsx') -Destination (Join-Path $web 'src/main.jsx')
        } else {
            Copy-Item -LiteralPath (Join-Path $templates 'vue.vue') -Destination (Join-Path $web 'src/App.vue')
            Copy-Item -LiteralPath (Join-Path $templates 'vue-main.js') -Destination (Join-Path $web 'src/main.js')
        }
    }
    Render 'README.template' (Join-Path $dest 'README.md')
    Copy-Item -LiteralPath (Join-Path $root 'LICENSE') -Destination $dest
    Write-File (Join-Path $dest '.gitignore') "**/target/`n**/node_modules/`n**/dist/`n.env`n.env.*`n"
} catch {
    Remove-Item -LiteralPath $dest -Force -Recurse
    throw
}
$dest
