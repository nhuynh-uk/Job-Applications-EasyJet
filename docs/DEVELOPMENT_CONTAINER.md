# Java Development Container

The `.devcontainer/devcontainer.json` configuration provides a VS Code Dev Container with:

- Microsoft OpenJDK 25
- Gradle 9.9.1
- Node.js 22 for frontend tooling
- Java and Gradle VS Code extensions
- Forwarded ports `8080` (Spring Boot) and `5173` (Vite)

The container is a development environment, not the application deployment image. Docker-in-Docker is intentionally not configured: the exercise does not require the backend to build or launch nested containers.

## Open the development container

1. Install Docker Desktop and Visual Studio Code with the Dev Containers extension.
2. Start Docker Desktop and wait for its engine to become ready.
3. Open the solution repository in VS Code.
4. Run **Dev Containers: Reopen in Container** from the Command Palette.
5. In the container terminal, verify `java -version`, `gradle --version`, and `node --version`.

Use the repository wrapper (`./gradlew`) so builds use the project's pinned Gradle distribution, for example `./gradlew bootRun`.

## AWS configuration

AWS credentials and network access are not required to create or use this development container. Keep local runs configurable through environment variables or Spring property overrides. AWS Parameter Store and Secrets Manager remain deployment-only assumptions; do not put credentials in the container configuration or repository.

## Exercise frontend and data

The supplied React application (`frontend/`) and source data (`data/`) are part of this repository, so they are available inside the container. Keep the original event and SLA files read-only. See [FRONTEND_INTEGRATION.md](FRONTEND_INTEGRATION.md) for running the frontend against the backend.

## Validation

The Dev Container image was built successfully with the Dev Containers CLI. Running the image confirmed Microsoft OpenJDK `25.0.5.1`, Gradle `9.9.1`, and Node.js `v22.23.5`.
