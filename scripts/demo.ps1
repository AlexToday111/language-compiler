param([switch]$Pause)

$ErrorActionPreference = 'Stop'
Push-Location (Join-Path $PSScriptRoot '..')
try {
    $jar = 'target/projectd.jar'
    $source = 'examples/demo/pipeline.d'
    if (-not (Test-Path -LiteralPath $jar)) { throw 'Build the project first: mvn clean verify' }

    function Show-Step([string]$title) {
        if ($Pause) { Read-Host 'Press Enter to continue' | Out-Null }
        Write-Host "`n$title"
    }
    function Invoke-ProjectD([string[]]$CliArgs, [int]$ExpectedCode = 0, [string]$ExpectedOutput = '') {
        # Merge streams so expected diagnostics also work under Windows PowerShell 5.1.
        $savedPreference = $ErrorActionPreference
        $ErrorActionPreference = 'Continue'
        $output = & java -jar $jar @CliArgs 2>&1
        $code = $LASTEXITCODE
        $ErrorActionPreference = $savedPreference
        $output | ForEach-Object { Write-Host $_ }
        if ($code -ne $ExpectedCode) { throw "Expected exit code $ExpectedCode, got $code" }
        if ($ExpectedOutput -and (($output | Out-String).Trim() -ne $ExpectedOutput)) {
            throw "Expected output: $ExpectedOutput"
        }
        if ($ExpectedCode -eq 6 -and ($output | Out-String) -notmatch 'UNDECLARED_VARIABLE') {
            throw 'Expected an undeclared-variable diagnostic'
        }
    }

    Write-Host '1. Source code'
    Get-Content -LiteralPath $source
    Show-Step '2. Tokenization'
    Invoke-ProjectD -CliArgs @('--tokens', $source)
    Show-Step '3. AST construction: multiplication binds before addition'
    Invoke-ProjectD -CliArgs @('--ast', $source)
    Show-Step '4. Semantic validation'
    Invoke-ProjectD -CliArgs @('--check', $source)
    Show-Step '5. AST optimization: the expression folds to IntegerLiteral: 11'
    Invoke-ProjectD -CliArgs @('--compare', $source)
    Show-Step '6. Normal execution'
    Invoke-ProjectD -CliArgs @($source) -ExpectedOutput '11'
    Show-Step '7. Optimized execution'
    Invoke-ProjectD -CliArgs @('--optimize', $source) -ExpectedOutput '11'
    Show-Step '8. Semantic error: a branch-local variable is unavailable outside its scope'
    $invalid = 'examples/invalid/out-of-scope-variable.d'
    Get-Content -LiteralPath $invalid
    Invoke-ProjectD -CliArgs @('--check', $invalid) -ExpectedCode 6
    Write-Host "`nDemonstration completed."
} finally {
    Pop-Location
}
