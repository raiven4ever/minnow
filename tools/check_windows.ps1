param(
    [Parameter(Mandatory)][string] $Msi,
    [Parameter(Mandatory)][string] $Image,
    [Parameter(Mandatory)][string] $Version
)
$ErrorActionPreference = 'Stop'
$installer = New-Object -ComObject WindowsInstaller.Installer
$db = $installer.OpenDatabase((Resolve-Path -LiteralPath $Msi).Path, 0)
function Read-MinnowColumn([string] $Query) {
    $view = $db.OpenView($Query)
    try {
        [void]$view.Execute()
        while ($row = $view.Fetch()) { $row.StringData(1) }
    } finally { [void]$view.Close() }
}

$upgrade = '{87D88DEC-F3DA-480D-A63A-B63B0DCE0581}'
if ($upgrade -notin @(Read-MinnowColumn 'SELECT UpgradeCode FROM Upgrade')) { throw 'Missing upgrade path' }
if ('ALLUSERS' -in @(Read-MinnowColumn 'SELECT Property FROM Property')) { throw 'Expected a per-user MSI' }
if ((Read-MinnowColumn "SELECT Value FROM Property WHERE Property='ProductVersion'") -ne $Version) {
    throw 'Wrong MSI version'
}
if ((Read-MinnowColumn "SELECT Directory_Parent FROM Directory WHERE Directory='INSTALLDIR'") -ne 'LocalAppDataFolder' -or
    (Read-MinnowColumn "SELECT DefaultDir FROM Directory WHERE Directory='INSTALLDIR'") -ne 'Minnow') {
    throw 'Unexpected install location'
}
if (Read-MinnowColumn "SELECT File FROM File WHERE FileName='Minnow.exe'") { throw 'Unexpected native launcher' }
# The old jpackage uninstall recursively deletes its application directory.
$previous = 0
foreach ($action in 'MoveFiles', 'InstallExecute', 'RemoveExistingProducts', 'InstallFiles', 'CreateShortcuts') {
    $sequence = [int](Read-MinnowColumn "SELECT Sequence FROM InstallExecuteSequence WHERE Action='$action'")
    if ($sequence -le $previous) { throw "Unsafe upgrade sequence at $action" }
    $previous = $sequence
}
foreach ($pattern in 'minnow.db*', '*.properties') {
    $query = "SELECT DestFolder FROM MoveFile WHERE SourceName='$pattern' AND SourceFolder='INSTALLDIR'"
    if ((Read-MinnowColumn $query) -ne 'ProfileDir') { throw "Missing profile migration for $pattern" }
}
$launcher = Read-MinnowColumn "SELECT File FROM File WHERE FileName='javaw.exe'"
if (!$launcher) { throw 'Missing bundled Java launcher' }
$main = 'io.github.raiven4ever.minnow.desktop.WindowKt'
$arguments = "-Dminnow.version=$Version -Djpackage.app-version=$Version " +
    '-Dminnow.engines=app\engines --enable-native-access=ALL-UNNAMED -cp "app\Minnow.jar;app\*" ' + $main
foreach ($folder in 'DesktopFolder', 'ProgramMenuFolder') {
    $where = "FROM Shortcut WHERE Directory_='$folder'"
    if ((Read-MinnowColumn "SELECT Target $where") -cne "[#$launcher]" -or
        (Read-MinnowColumn "SELECT WkDir $where") -cne 'INSTALLDIR' -or
        (Read-MinnowColumn "SELECT Arguments $where") -cne $arguments) {
        throw "Invalid Minnow shortcut in $folder"
    }
}

# Exercise the exact runtime and working directory without opening a desktop window.
$java = Join-Path $Image 'runtime/bin/javaw.exe'
$signature = Get-AuthenticodeSignature -LiteralPath $java
if ($signature.Status -ne 'Valid') { throw "Bundled launcher signature: $($signature.Status)" }
Write-Output "Java publisher: $($signature.SignerCertificate.Subject)"
$tests = (Resolve-Path "$PSScriptRoot/../desktop/build/classes/java/test").Path
$probe = $arguments.Replace('app\*"', "app\*;$tests" + '"').Replace($main, 'io.github.raiven4ever.minnow.desktop.EngineSmoke app\engines')
$log = Join-Path (Split-Path $Image) 'engine-smoke'
$process = Start-Process -WindowStyle Hidden -FilePath $java -WorkingDirectory $Image -ArgumentList $probe -PassThru -Wait -RedirectStandardOutput "$log.log" -RedirectStandardError "$log.err"
Get-Content "$log.log"
Get-Content "$log.err"
if (!(Select-String -LiteralPath "$log.log" -SimpleMatch 'Packaged Lute rendered Home offscreen.' -Quiet)) {
    throw 'Packaged Home check did not run'
}
if ($process.ExitCode -ne 0) { throw "Packaged runtime failed with exit code $($process.ExitCode)" }
