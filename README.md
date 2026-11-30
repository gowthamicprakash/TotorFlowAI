# TutorFlow AI

**Your AI-powered business management assistant for independent teachers and class-based businesses.**

TutorFlow AI helps independent teachers and instructors manage their day-to-day business operations through an AI-powered assistant and a centralized dashboard.

Instead of navigating multiple screens and manually entering information, teachers can interact with the assistant to manage their academy operations.

## Key Features

- AI-powered conversational assistant
- Teacher and academy management
- Student management
- Branch management
- Batch management
- Attendance management
- Fee management
- Centralized teacher dashboard

## Technology Stack

| Component | Technology |
|---|---|
| Frontend | React, Vite |
| Backend | Java 21, Spring Boot |
| Database | PostgreSQL 16 |
| Frontend Server | Nginx |
| Containerization | Docker, Docker Compose |

## Prerequisites

Before running the application, install:

1. [Docker Desktop](https://www.docker.com/products/docker-desktop/)
2. Git (optional, for cloning the repository)

Make sure Docker Desktop is running.

You do not need to install Java, Node.js, Maven, or PostgreSQL separately when using the Docker setup.

## Getting Started

### 1. Clone the repository

```bash
git clone YOUR_PUBLIC_GITHUB_REPOSITORY_URL
cd TutorFlowAI
```

Replace the repository URL with the actual public GitHub repository URL.

### 2. Configure environment variables

Create your local environment file from the example:

**Windows PowerShell:**

```powershell
Copy-Item .env.example .env
```

Open `.env` and replace the placeholder values with your own secure values.

Required configuration includes:

- PostgreSQL database name
- PostgreSQL username
- PostgreSQL password
- JWT secret

The default AI provider is `rules`. Configure an AI provider API key only if required for the provider you intend to use.

**Important:** Never commit your `.env` file or expose your API keys and passwords.

### 3. Build and start the application

From the project root directory, execute:

```bash
docker compose up --build -d
```

Docker Compose will build and start the following services:

- PostgreSQL database
- Spring Boot backend
- React frontend served through Nginx

### 4. Verify the containers

Run:

```bash
docker compose ps
```

Check that all three services are running and that PostgreSQL reports a healthy status.

### 5. Access TutorFlow AI

Open your browser:

**Application:** http://localhost:3000

The backend is accessible internally through Docker Compose, and the frontend's Nginx server proxies API requests to the backend.

## Useful Docker Commands

Check running containers:

```bash
docker compose ps
```

View all service logs:

```bash
docker compose logs
```

View backend logs:

```bash
docker compose logs backend
```

View frontend logs:

```bash
docker compose logs frontend
```

View database logs:

```bash
docker compose logs db
```

Stop the application:

```bash
docker compose down
```

Start the application again:

```bash
docker compose up -d
```

**Database persistence:** PostgreSQL data is stored in a Docker named volume. Running `docker compose down` does not delete that volume.

Do not use `docker compose down -v` unless you intentionally want to delete the database volume and its data.

## Application Architecture

```text
             Teacher
                |
                v
       React Frontend
         (Port 3000)
                |
                v
          Nginx Server
                |
                v
       Spring Boot Backend
          (Port 8080)
                |
                v
           PostgreSQL
       (Docker internal 5432)
```

The PostgreSQL container is exposed on host port `5433` to avoid conflicts with an existing local PostgreSQL installation.

## Project Structure

```text
TutorFlowAI/
│
├── backend/
│   ├── src/
│   ├── pom.xml
│   └── Dockerfile
│
├── frontend/
│   ├── src/
│   ├── package.json
│   ├── nginx.conf
│   └── Dockerfile
│
├── docker-compose.yml
├── .env.example
├── .gitignore
└── README.md
```

## Security Notes

- Environment-specific secrets are maintained in `.env`.
- `.env` is excluded from Git.
- `.env.example` provides the configuration template without actual secrets.
- Each reviewer should configure their own local environment variables.

## Future Enhancements

TutorFlow AI can be extended with additional capabilities such as:

- Multilingual conversational support
- Expanded voice-first workflows
- Student-facing dashboard
- Additional AI-powered business insights
- More integrations for independent instructors

---

**TutorFlow AI – Simplifying everyday business management through AI.**
