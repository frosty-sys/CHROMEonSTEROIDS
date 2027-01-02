; Chrome on Steroids — Inno Setup Windows Installer Script
; Produces ChromeOnSteroids-Setup.exe from the rebranded LibreWolf output directory.

#ifndef MyAppVersion
  #define MyAppVersion "0.21"
#endif

#ifndef MyAppVersion4
  #define MyAppVersion4 MyAppVersion + ".0.0"
#endif

#ifndef SourceDir
  #define SourceDir "..\build\ChromeOnSteroids"
#endif

#ifndef OutputDir
  #define OutputDir "..\build\dist"
#endif

#define MyAppName "Chrome on Steroids"
#define MyAppPublisher "frosty-sys"
#define MyAppURL "https://github.com/frosty-sys/CHROMEonSTEROIDS"
#define MyAppExeName "ChromeOnSteroids.exe"
#define MyAgentXpiName "chrome-on-steroids-agent@frostysys.xpi"

[Setup]
AppId={{8F3B4A7E-9C1D-4E5A-B62C-7D0F9E4A1C20}
AppName={#MyAppName}
AppVersion={#MyAppVersion}
AppVerName={#MyAppName} v{#MyAppVersion}
AppPublisher={#MyAppPublisher}
AppPublisherURL={#MyAppURL}
AppSupportURL={#MyAppURL}/releases
AppUpdatesURL={#MyAppURL}/releases
DefaultDirName={autopf}\{#MyAppName}
DefaultGroupName={#MyAppName}
DisableProgramGroupPage=yes
PrivilegesRequired=lowest
PrivilegesRequiredOverridesAllowed=dialog
ArchitecturesAllowed=x64compatible
ArchitecturesInstallIn64BitMode=x64compatible
OutputDir={#OutputDir}
OutputBaseFilename=ChromeOnSteroids-Setup
SetupIconFile={#SourceDir}\ChromeOnSteroids.ico
UninstallDisplayIcon={app}\ChromeOnSteroids.ico
UninstallDisplayName={#MyAppName}
Compression=lzma2/max
SolidCompression=yes
WizardStyle=modern
CloseApplications=yes
RestartApplications=no
VersionInfoVersion={#MyAppVersion4}
VersionInfoCompany={#MyAppPublisher}
VersionInfoDescription={#MyAppName} Windows Installer
VersionInfoProductName={#MyAppName}
VersionInfoProductVersion={#MyAppVersion}

[Languages]
Name: "english"; MessagesFile: "compiler:Default.isl"

[Tasks]
Name: "desktopicon"; Description: "{cm:CreateDesktopIcon}"; GroupDescription: "{cm:AdditionalIcons}"; Flags: unchecked

[Files]
Source: "{#SourceDir}\*"; DestDir: "{app}"; Flags: ignoreversion recursesubdirs createallsubdirs; Excludes: "ChromeOnSteroids-Profile\*"
Source: "{#SourceDir}\ChromeOnSteroids-Profile\*"; DestDir: "{app}\ChromeOnSteroids-Profile"; Flags: onlyifdoesntexist recursesubdirs createallsubdirs

[Icons]
Name: "{autoprograms}\{#MyAppName}"; Filename: "{app}\{#MyAppExeName}"; IconFilename: "{app}\ChromeOnSteroids.ico"; Comment: "Launch Chrome on Steroids"
Name: "{autodesktop}\{#MyAppName}"; Filename: "{app}\{#MyAppExeName}"; IconFilename: "{app}\ChromeOnSteroids.ico"; Tasks: desktopicon; Comment: "Launch Chrome on Steroids"

[Run]
Filename: "{app}\{#MyAppExeName}"; Description: "{cm:LaunchProgram,{#StringChange(MyAppName, '&', '&&')}}"; Flags: nowait postinstall skipifsilent

[UninstallDelete]
Type: files; Name: "{app}\app\distribution\policies.json"

[Code]
function FilePathToFileUri(const FilePath: string): string;
var
  Normalized: string;
begin
  Normalized := FilePath;
  StringChangeEx(Normalized, '\', '/', True);
  StringChangeEx(Normalized, '%', '%25', True);
  StringChangeEx(Normalized, ' ', '%20', True);
  Result := 'file:///' + Normalized;
end;

procedure WriteExactPoliciesJson();
var
  DistDir: string;
  TplPath: string;
  OutPath: string;
  XpiPath: string;
  TplAnsi: AnsiString;
  Content: string;
begin
  DistDir := ExpandConstant('{app}\app\distribution');
  TplPath := DistDir + '\policies.template.json';
  OutPath := DistDir + '\policies.json';
  XpiPath := DistDir + '\extensions\{#MyAgentXpiName}';

  if FileExists(TplPath) and FileExists(XpiPath) then
  begin
    if LoadStringFromFile(TplPath, TplAnsi) then
    begin
      Content := String(TplAnsi);
      StringChangeEx(Content, '__COS_AGENT_XPI_URL__', FilePathToFileUri(XpiPath), True);
      SaveStringToFile(OutPath, Content, False);
    end;
  end;
end;

procedure CurStepChanged(CurStep: TSetupStep);
begin
  if CurStep = ssPostInstall then
  begin
    WriteExactPoliciesJson();
  end;
end;
