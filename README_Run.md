# Running Third Party to Intervals.icu (tp2intervals)

This project integrates third-party workout data with [Intervals.icu](https://intervals.icu), featuring a Kotlin/Spring Boot backend and an Angular frontend.

---

## 🛠 Local Development (Without Docker)

### 1. Backend (Spring Boot - Java 21)

- **Via CLI (Command Line):**
  ```bash
  cd boot
  ./gradlew bootRun --args='--spring.profiles.active=dev'
  ```
  *(Or simply `./gradlew bootRun`)*

- **Via IntelliJ IDEA / IDE:**
  - Run configuration: **`boot`** (or create a Spring Boot configuration with):
    - **Main class:** `org.freekode.tp2intervals.Application`
    - **Active profiles:** `dev`
    - **JDK:** Java 21
  - **API available at:** `http://localhost:8081`

### 2. Frontend (Angular)

- **Via CLI (Command Line):**
  ```bash
  cd ui
  npm install
  npm run dev
  ```
  *(Or `ng serve`)*

- **Via IntelliJ IDEA / IDE:**
  - Run configuration: **`ui`** (npm script `dev`)
  - **View at:** `http://localhost:4200` (with live reload proxying API calls to backend)

### 3. Run Both Concurrently in IntelliJ IDEA

- Execute the Compound Run Configuration: **`Application`**
  - This simultaneously launches both the **`boot`** backend and **`ui`** frontend tasks.

---

## 💻 Docker Execution Modes

### 1. Development Mode (Separate Containers)
Best for containerized development with hot-reloading for the frontend.

```bash
docker-compose up --build
```
- **Backend:** `http://localhost:8080` (Docker maps the app's internal port to the development port)
- **Frontend:** `http://localhost:4200` (with live-reload)
- **Containers:** `tp2intervals-backend` and `tp2intervals-frontend`

### 2. Production / Cloud Mode (Unified Single Container)
Packages the compiled Angular frontend directly inside the Spring Boot JAR. This matches the Google Cloud Run deployment setup.

```bash
# Build the unified image
docker build -t tp2intervals .

# Run the container
docker run -d --name tp2intervals-app -p 8080:8080 tp2intervals
```
- **Unified URL:** `http://localhost:8080` (Spring Boot serves both API endpoints and the Angular static assets)

---

## 🖥 Desktop App (Electron)

To build the desktop package for the current host system and CPU architecture, run the script from a Bash-compatible shell. It supports macOS Intel and Apple Silicon, Linux x64, and Windows x64.

```bash
./create-app.sh
```
- macOS output: `electron/dist/mac-{x64|arm64}/tp2intervals.app`
- Linux output: `electron/dist/linux-unpacked`
- Windows output: `electron/dist/win-unpacked`

For a local unsigned macOS test package, use `TP2_SKIP_CODE_SIGNING=1 ./create-app.sh`. Linux arm64 is unavailable until a matching JRE is added to `jdktool/jdks.csv`.

---

## ☁️ Google Cloud Run Deployment

Deployment is automated via GitHub Actions on push to the `main` branch.
- GitHub Actions builds the unified image via `Dockerfile` and deploys a single container service to Google Cloud Run.

## 🐳 GHCR and VPS Deployment

On pushes to `main`, GitHub Actions builds a Linux ARM64 image, publishes it to GitHub Container Registry, then updates the VPS over SSH. The `vps` GitHub environment must contain `VPS_HOST`, `VPS_USER`, `VPS_PORT`, `VPS_HOST_KEY`, and `VPS_SSH_KEY` secrets.

The VPS deployment uses `/home/ubuntu/tp2intervals` and keeps SQLite data in its `data/` directory. On first deployment, the script copies the existing database from `/var/www/tp2intervals/backend/tp2intervals.sqlite` when present. The container joins the existing `opengym_default` Docker network so the Cloudflare Tunnel can reach it as `tp2intervals:8080` at `https://tp2intervals.rodrigobrancaglion.dev`. The existing Nginx site and static installation remain untouched.

For a local ARM64 image test, run `docker buildx build --platform linux/arm64 --load -t tp2intervals:test .`.
