$ErrorActionPreference='Stop'
try {
 if($PSVersionTable.PSVersion.Major -lt 5){throw 'PowerShell 5.1 and .NET Framework 4.7.2 required.'}
 $os=[Environment]::OSVersion.Version
 $modern=(Get-ItemProperty 'HKLM:\SOFTWARE\Microsoft\Windows NT\CurrentVersion' -ErrorAction SilentlyContinue).CurrentMajorVersionNumber
 if($modern -ge 10){$os=[Version]'10.0'}
 if($os.Major -lt 6 -or ($os.Major -eq 6 -and $os.Minor -lt 1)){throw 'Windows 7 SP1 or later required.'}
 $cpu=$env:PROCESSOR_ARCHITEW6432;if(!$cpu){$cpu=$env:PROCESSOR_ARCHITECTURE}
 $arch=if($cpu -eq 'ARM64'){'arm64'}elseif($cpu -eq 'AMD64'){'x64'}else{'ia32'}
 $v=if($os.Major -lt 10){'22.3.27'}elseif($arch -eq 'ia32'){'43.9.2'}else{'45.7.0'}
 [Net.ServicePointManager]::SecurityProtocol=[Net.SecurityProtocolType]::Tls12
 Add-Type -AssemblyName System.IO.Compression.FileSystem
 $base=Join-Path $env:LOCALAPPDATA 'Internet Explorer Public'
 New-Item -ItemType Directory -Force $base | Out-Null
 $runtime=Join-Path $base ('runtime-'+$v+'-'+$arch)
 $stage=Join-Path $env:TEMP ('IE-public-'+[Guid]::NewGuid().ToString('N'))
 New-Item -ItemType Directory -Force $stage | Out-Null
 try {
 if(!(Test-Path (Join-Path $runtime 'electron.exe'))){
  $name="electron-v$v-win32-$arch.zip";$url="https://github.com/electron/electron/releases/download/v$v";$zip=Join-Path $stage $name
  $client=New-Object Net.WebClient;$client.Headers['User-Agent']='Internet Explorer Setup'
  Write-Host "Downloading official Electron $v ($arch)..."
  $sums=$client.DownloadString("$url/SHASUMS256.txt");$client.DownloadFile("$url/$name",$zip)
  $line=$sums -split "\n" | Where-Object {$_ -match ('^[a-fA-F0-9]{64}\s+\*?'+[regex]::Escape($name)+'\s*$')} | Select-Object -First 1
  if(!$line){throw 'Missing SHA-256.'}
  if((Get-FileHash $zip -Algorithm SHA256).Hash -ne ($line.Trim() -split '\s+')[0]){throw 'SHA-256 mismatch.'}
  $r=Join-Path $stage 'runtime';[IO.Compression.ZipFile]::ExtractToDirectory($zip,$r)
  if(!(Test-Path (Join-Path $r 'electron.exe'))){throw 'Invalid runtime.'}
  if(Test-Path $runtime){Remove-Item -LiteralPath $runtime -Force -Recurse}
  Move-Item -LiteralPath $r -Destination $runtime
 }
 $appdir=Join-Path $base 'app';$newApp=Join-Path $stage 'app'
 [IO.Compression.ZipFile]::ExtractToDirectory((Join-Path $PSScriptRoot 'app.zip'),$newApp)
 if(Test-Path $appdir){Remove-Item -LiteralPath $appdir -Force -Recurse}
 Move-Item -LiteralPath $newApp -Destination $appdir
 $shell=New-Object -ComObject WScript.Shell
 $exe=Join-Path $runtime 'electron.exe';$ico=Join-Path $appdir 'icon.ico'
 foreach($folder in @([Environment]::GetFolderPath('Desktop'),[Environment]::GetFolderPath('Programs'))){
 $oldLink=Join-Path $folder 'Internet Explorer Community.lnk'
 $newLink=Join-Path $folder 'Internet Explorer.lnk'
 # Keep shortcuts belonging to other applications intact.
 if(Test-Path -LiteralPath $newLink){
   $existing=$shell.CreateShortcut($newLink)
   if(!$existing.TargetPath.StartsWith($base+'\',[StringComparison]::OrdinalIgnoreCase)){
     $ourFolder=Join-Path $folder 'Internet Explorer (project)'
     New-Item -ItemType Directory -Force $ourFolder | Out-Null
     $newLink=Join-Path $ourFolder 'Internet Explorer.lnk'
     if(Test-Path -LiteralPath $newLink){
       $existing=$shell.CreateShortcut($newLink)
       if(!$existing.TargetPath.StartsWith($base+'\',[StringComparison]::OrdinalIgnoreCase)){continue}
     }
   }
 }
 $link=$shell.CreateShortcut($newLink);$link.TargetPath=$exe;$link.Arguments='"'+$appdir+'"';$link.WorkingDirectory=$appdir;$link.IconLocation=$ico+',0';$link.Save()
 if(Test-Path -LiteralPath $oldLink){$previous=$shell.CreateShortcut($oldLink);if($previous.TargetPath.StartsWith($base+'\',[StringComparison]::OrdinalIgnoreCase)){Remove-Item -LiteralPath $oldLink -Force}}
 }
 Start-Process -FilePath $exe -ArgumentList ('"'+$appdir+'"')
 }finally{if(Test-Path $stage){Remove-Item -LiteralPath $stage -Force -Recurse -ErrorAction SilentlyContinue}}
}catch{Write-Host $_.Exception.Message -ForegroundColor Red;Read-Host 'Enter to close';exit 1}