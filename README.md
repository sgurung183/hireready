# HireReady

> **Demo / Early Stage** — This is an initial proof-of-concept. Only the Gemini provider is implemented. Results should be treated as a starting point, not a production-ready output.

A resume optimizer REST API built with Spring Boot. Upload your resume (PDF) and paste a job description — HireReady sends both to an LLM and returns a tailored resume with a match score.

## Tech Stack

- **Java 21** / **Spring Boot 4.2**
- **Spring Security** + **JWT** (JJWT 0.11.5) — stateless auth
- **Spring Data JPA** + **PostgreSQL 15**
- **Apache PDFBox** — PDF text extraction
- **Google Gemini 3.5 Flash-Lite** — LLM provider
- **Flyway** — database migrations
- **Lombok**

## Prerequisites

- Java 21+
- Maven
- Docker (for PostgreSQL)
- A [Google AI Studio](https://aistudio.google.com) API key

## Setup

**1. Clone and enter the project**
```bash
git clone <repo-url>
cd hireready
```

**2. Start the database**
```bash
docker-compose up -d
```

**3. Set environment variables**

Copy `.env.example` to `.env` and fill it in. The app loads it on startup, and git ignores it.

- `JWT_SECRET` is required. The app won't start without a private value of at least 32 characters. Generate one with `openssl rand -base64 48`.
- `GOOGLE_API_KEY` is needed to optimize resumes. For real users, use a key from a project with billing enabled: Google may use free-tier content to improve its products, and people may review it.

**4. Run the app**
```bash
# Windows
mvnw.cmd spring-boot:run

# macOS/Linux
./mvnw spring-boot:run
```

The API is available at `http://localhost:8080`.

## API Endpoints

All endpoints except `/api/auth/**` require a `Authorization: Bearer <token>` header.

### Auth

| Method | Endpoint | Description |
|--------|----------|-------------|
| POST | `/api/auth/register` | Register a new user, returns JWT |
| POST | `/api/auth/login` | Login, returns JWT |

**Register body:**
```json
{
  "fullName": "Jane Doe",
  "email": "jane@example.com",
  "password": "secret123",
  "visaStatus": "OPT"
}
```
Visa status options: `F1`, `OPT`, `CPT`, `H1B`, `CITIZEN`, `OTHER`

**Login body:**
```json
{
  "email": "jane@example.com",
  "password": "secret123"
}
```

### Resumes

| Method | Endpoint | Description |
|--------|----------|-------------|
| POST | `/api/resumes/upload` | Upload a PDF resume |
| GET | `/api/resumes/{id}` | Get a resume by ID |
| GET | `/api/resumes/findAll` | List all resumes for the authenticated user |
| PUT | `/api/resumes/setMain/{id}` | Make a resume the main one |
| DELETE | `/api/resumes/{id}` | Delete a resume |

Upload uses `multipart/form-data` with a `file` field (PDF only). Optionally include `isMain=true` to mark it as your primary resume.

### Optimize

| Method | Endpoint | Description |
|--------|----------|-------------|
| POST | `/api/optimize/{resumeId}` | Optimize a resume against a job description |
| GET | `/api/optimize/{resumeId}/history` | Get optimization history for a resume |

**Optimize body:**
```json
{
  "jobDescriptionText": "We are looking for a software engineer with 3+ years of experience..."
}
```

**Optimize response:**
```json
{
  "id": 1,
  "optimizedText": "...",
  "matchScore": 87.5,
  "unverifiedClaims": ["Kubernetes"],
  "missingRequirements": ["Kubernetes"],
  "createdAt": "2026-05-04T12:00:00"
}
```

- `unverifiedClaims`: numbers, names and qualifications in the rewritten resume that the original doesn't contain. The API asks the AI once to remove them, then reports any that remain. Show these to the user to confirm.
- `missingRequirements`: things the job asks for that the resume doesn't show.

The check can miss an invented claim made of ordinary words, and can flag a harmless rewording.

## Errors

Errors are plain text. `400` means the input can't be used, `401` means log in again, `404` not found, `409` email already registered, `413` file over 5 MB, and `502` the AI service failed.

## Tests

```bash
./mvnw test
```

The tests start their own PostgreSQL and a stand-in for Gemini, so they need no Docker, database or API key.

## Project Structure

```
src/main/java/com/hireready/hireready/
├── config/         # CORS config
├── controller/     # AuthController, ResumeController, OptimizeController
├── dto/
│   ├── request/    # RegisterRequest, LoginRequest, OptimizeRequest
│   └── response/   # AuthResponse, ResumeResponse, OptimizeResponse
├── entity/         # User, Resume, OptimizationResult, Role, VisaStatus
├── exception/      # GlobalExceptionHandler, ResourceNotFoundException, InvalidCredentialsException
├── repository/     # UserRepository, ResumeRepository, OptimizationResultRepository
├── security/       # JwtUtil, JwtFilter, CustomUserDetailsService, SecurityConfig
└── service/
    ├── llm/        # LlmProvider interface, GeminiProvider
    ├── AuthService.java
    ├── ResumeService.java
    ├── ClaimChecker.java   # finds facts the original resume does not contain
    └── OptimizeService.java
```

## Data Model

```
User ──< Resume ──< OptimizationResult
```

- **User** — stores credentials, visa status, and role
- **Resume** — stores extracted plain text (not the raw PDF binary), linked to one user
- **OptimizationResult** — stores the optimized resume text and match score, linked to one resume

## Adding a New LLM Provider

The LLM layer is provider-agnostic. Implement the `LlmProvider` interface:

```java
public interface LlmProvider {
    LlmResult optimize(String resumeContent, String jobDescription, List<String> claimsToRemove);
}
```

Then register your implementation as a `@Service` and swap it in via Spring's dependency injection or a configuration flag.

## Environment Variables

| Variable | Required | Default | Description |
|----------|----------|---------|-------------|
| `JWT_SECRET` | Yes | — | JWT signing secret, at least 32 characters |
| `GOOGLE_API_KEY` | To optimize | — | Google AI Studio API key for Gemini |
| `GEMINI_MODEL` | No | `gemini-3.5-flash-lite` | Gemini model to use |
| `GEMINI_TIMEOUT_MS` | No | `60000` | How long to wait for Gemini |
| `CORS_ALLOWED_ORIGINS` | No | `http://localhost:3000,http://localhost:5173` | Websites allowed to call the API |
| `JWT_EXPIRATION` | No | `86400000` (24h) | Token expiry in milliseconds |
