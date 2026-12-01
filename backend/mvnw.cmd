@REM ----------------------------------------------------------------------------
@REM Licensed to the Apache Software Foundation (ASF) under one
@REM or more contributor license agreements.  See the NOTICE file
@REM distributed with this work for additional information
@REM regarding copyright ownership.  The ASF licenses this file
@REM to you under the Apache License, Version 2.0 (the
@REM "License"); you may not use this file except in compliance
@REM with the License.  You may obtain a copy of the License at
@REM
@REM    http://www.apache.org/licenses/LICENSE-2.0
@REM
@REM Unless required by applicable law or agreed to in writing,
@REM software distributed under the License is distributed on an
@REM "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
@REM KIND, either express or implied.  See the License for the
@REM specific language governing permissions and limitations
@REM under the License.
@REM ----------------------------------------------------------------------------
@echo off
@setlocal

set "MVNW_BASEDIR=%~dp0"
if "%MVNW_BASEDIR:~-1%"=="\" set "MVNW_BASEDIR=%MVNW_BASEDIR:~0,-1%"

where /q powershell
if %ERRORLEVEL% NEQ 0 (
  echo Cannot run mvnw.cmd without powershell >&2
  exit /b 1
)

for /f "usebackq tokens=1* delims==" %%A in ("%MVNW_BASEDIR%\.mvn\wrapper\maven-wrapper.properties") do (
  if "%%A"=="distributionUrl" set "MVNW_URL=%%B"
)

if not defined MVNW_URL (
  echo distributionUrl not found in .mvn\wrapper\maven-wrapper.properties >&2
  exit /b 1
)

for /f "usebackq delims=" %%A in (`powershell -NoProfile -Command "$u='%MVNW_URL%'; $h=[System.BitConverter]::ToString((New-Object System.Security.Cryptography.SHA256Managed).ComputeHash([System.Text.Encoding]::UTF8.GetBytes($u))).Replace('-','').ToLower().Substring(0,8); $base=if($env:MAVEN_USER_HOME){$env:MAVEN_USER_HOME}else{Join-Path $env:USERPROFILE '.m2'}; $dest=Join-Path $base ('wrapper\dists\apache-maven-' + $h); $mvn=Get-ChildItem -Path $dest -Filter 'mvn.cmd' -Recurse -ErrorAction SilentlyContinue | Select-Object -First 1; if(-not $mvn){ New-Item -ItemType Directory -Force -Path $dest | Out-Null; $zip=Join-Path $dest 'maven.zip'; [Net.ServicePointManager]::SecurityProtocol=[Net.SecurityProtocolType]::Tls12; Invoke-WebRequest -Uri $u -OutFile $zip; Expand-Archive -Path $zip -DestinationPath $dest -Force; Remove-Item $zip -Force; $mvn=Get-ChildItem -Path $dest -Filter 'mvn.cmd' -Recurse | Select-Object -First 1 }; Write-Output $mvn.FullName"`) do set "MVN_CMD=%%A"

if not defined MVN_CMD (
  echo Failed to locate or download Maven via wrapper >&2
  exit /b 1
)

call "%MVN_CMD%" %*
exit /b %ERRORLEVEL%
