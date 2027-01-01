$ErrorActionPreference = 'Stop'
Set-Location "$PSScriptRoot/.."
$env:FLYWAY_TEST_PASSWORD=[Guid]::NewGuid().ToString('N')
$env:POSTGRES_PASSWORD=$env:FLYWAY_TEST_PASSWORD
$container=docker run --rm -d -e POSTGRES_PASSWORD -e POSTGRES_DB=msp_flyway_test -p 127.0.0.1::5432 postgres:16-alpine
if(!$container){throw "Disposable PostgreSQL unavailable"}
try {
$port=(docker port $container 5432/tcp).Split(':')[-1]
$env:FLYWAY_TEST_JDBC_URL="jdbc:postgresql://127.0.0.1:$port/msp_flyway_test"
$env:DB_URL=$env:FLYWAY_TEST_JDBC_URL
$env:SPRING_DATASOURCE_URL=$env:DB_URL
$env:SPRING_DATASOURCE_PASSWORD=$env:FLYWAY_TEST_PASSWORD
$env:SPRING_DATASOURCE_USERNAME='postgres'
$env:DB_USERNAME='postgres'
$env:DB_PASSWORD=$env:FLYWAY_TEST_PASSWORD
$env:JWT_SECRET=[Guid]::NewGuid().ToString('N')+[Guid]::NewGuid().ToString('N')
.\mvnw.cmd -B verify
if($LASTEXITCODE){throw "Maven verify failed"}
} finally {docker stop $container}
