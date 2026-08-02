$images = @(
    "python:3.12-slim",
    "node:20-slim",
    "eclipse-temurin:21-jdk-alpine",
    "gcc:13",
    "golang:1.22-alpine",
    "rust:1.77-slim"
)

Write-Host "Pulling Docker images for executionservice..."
foreach ($image in $images) {
    Write-Host ""
    Write-Host "docker pull $image"
    docker pull $image
    if ($LASTEXITCODE -ne 0) {
        throw "Failed to pull $image"
    }
}

Write-Host ""
Write-Host "Installed runner images:"
docker images --format "{{.Repository}}:{{.Tag}}" |
    Select-String "python:3.12-slim|node:20-slim|eclipse-temurin:21-jdk-alpine|gcc:13|golang:1.22-alpine|rust:1.77-slim"
