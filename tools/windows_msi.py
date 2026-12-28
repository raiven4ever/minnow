"""Build the per-user Windows installer from a signed JDK runtime and the desktop distribution."""
import hashlib
from pathlib import Path
import subprocess
import sys
import uuid
from xml.etree import ElementTree as ET


UPGRADE = "87D88DEC-F3DA-480D-A63A-B63B0DCE0581"
MAIN = "io.github.raiven4ever.minnow.desktop.WindowKt"
add = ET.SubElement


def identifier(path):
    return "d" + hashlib.sha256(path.as_posix().encode()).hexdigest()[:32]


def generate(image, version):
    base = image / "Minnow"
    wix = ET.Element("Wix", xmlns="http://schemas.microsoft.com/wix/2006/wi")
    product = add(wix, "Product", Id="*", Name="Minnow", Manufacturer="Minnow",
                  Version=version, Language="1033", UpgradeCode=UPGRADE)
    add(product, "Package", InstallerVersion="500", Compressed="yes", InstallScope="perUser")
    add(product, "MajorUpgrade", Schedule="afterInstallExecute", AllowSameVersionUpgrades="yes",
        DowngradeErrorMessage="A newer version of Minnow is already installed.")
    add(product, "MediaTemplate", EmbedCab="yes", CompressionLevel="mszip")
    add(product, "UIRef", Id="WixUI_Minimal")
    add(product, "WixVariable", Id="WixUILicenseRtf", Value="license.rtf")
    license_text = Path("UNLICENSE").read_text(encoding="utf8")
    (image / "license.rtf").write_text(
        r"{\rtf1\ansi Minnow\par Third-party licenses are included in app/engines.\par\par "
        + license_text.replace("\n", "\\par\n") + "}", encoding="ascii")
    root = add(product, "Directory", Id="TARGETDIR", Name="SourceDir")
    local = add(root, "Directory", Id="LocalAppDataFolder")
    install = add(local, "Directory", Id="INSTALLDIR", Name="Minnow")
    feature = add(product, "Feature", Id="Main", Title="Minnow", Level="1")

    # Per-user components use HKCU key paths. Only remove empty directories,
    # since the existing installation directory can contain the user's database.
    def component(parent):
        key = parent.get("Id")
        node = add(parent, "Component", Id="C" + key, Guid=str(uuid.uuid5(uuid.UUID(UPGRADE), key)))
        add(feature, "ComponentRef", Id=node.get("Id"))
        add(node, "RegistryValue", Root="HKCU", Key=r"Software\Minnow\Installer",
            Name=key, Type="integer", Value="1", KeyPath="yes")
        return node

    def payload(path, parent):
        node = component(parent)
        add(node, "RemoveFolder", Id="R" + parent.get("Id"), On="uninstall")
        for entry in sorted(path.iterdir()):
            rel = entry.relative_to(base)
            key = identifier(rel)
            if entry.is_dir():
                payload(entry, add(parent, "Directory", Id=key, Name=entry.name))
            else:
                add(node, "File", Id="F" + key, Source=str(entry), Name=entry.name)

    # jpackage releases through 0.9.0 recursively remove INSTALLDIR on uninstall.
    # Execute the data move before removal, then install the new files and shortcuts.
    data = add(local, "Directory", Id="ProfileDir", Name="MinnowData")
    migration = component(data)
    add(migration, "RemoveFolder", Id="EmptyProfile", On="uninstall")
    for key, mask in (("Database", "minnow.db*"), ("Preferences", "*.properties")):
        add(migration, "CopyFile", Id=key, SourceDirectory="INSTALLDIR",
            SourceName=mask, DestinationDirectory="ProfileDir", Delete="yes")
    sequence = add(product, "InstallExecuteSequence")
    add(sequence, "InstallExecute", After="MoveFiles").text = "WIX_UPGRADE_DETECTED"

    payload(base, install)
    launcher = base / "runtime/bin/javaw.exe"
    if not launcher.is_file() or not (base / "app/Minnow.jar").is_file():
        raise ValueError("Incomplete Minnow image")
    args = (f"-Dminnow.version={version} -Djpackage.app-version={version} "
            r'-Dminnow.engines=app\engines --enable-native-access=ALL-UNNAMED '
            r'-cp "app\Minnow.jar;app\*" ' + MAIN)
    for folder in ("DesktopFolder", "ProgramMenuFolder"):
        node = component(add(root, "Directory", Id=folder))
        add(node, "Shortcut", Id="Launch" + folder, Name="Minnow", WorkingDirectory="INSTALLDIR",
            Target="[#F" + identifier(launcher.relative_to(base)) + "]", Arguments=args)
    ET.ElementTree(wix).write(image / "Minnow.wxs", encoding="utf-8", xml_declaration=True)


if __name__ == "__main__":
    directory, release, output = sys.argv[1:]
    generate(Path(directory).resolve(), release)
    subprocess.run(["candle.exe", "-arch", "x64", "Minnow.wxs"], cwd=directory, check=True)
    subprocess.run(["light.exe", "-ext", "WixUIExtension", "-out", str(Path(output).resolve()),
                    "-pdbout", "Minnow.wixpdb", "Minnow.wixobj"], cwd=directory, check=True)
