# Smriti: PDF Study Assistant

Smriti lets you upload a PDF, ask questions about it and get answers with page citations. It can also summarize the document and create quizzes and flashcards.

## Features
- Upload a text-based PDF (up to 10 MB)
- Ask questions and see which pages were used
- Generate a summary, a 5-question quiz or 10 flashcards

## Tech stack
| Layer | Technology |
|---|---|
| Backend | Java 17, Spring Boot, Spring JDBC |
| Database | MySQL |
| PDF parsing | Apache PDFBox |
| AI | Gemini API (chat and embeddings) |
| Frontend | React (loaded from a CDN, no build step) |

## Architecture
```mermaid
flowchart LR
  UI[React page] --> API[ApiController]
  API --> RAG[RagService]
  RAG --> DB[(MySQL)]
  RAG --> AI[AiClient]
  AI --> G[Gemini API]
```

## How it works
Smriti uses Retrieval-Augmented Generation (RAG): the model receives relevant parts of your document along with the question.

**Upload**
1. PDFBox extracts the text page by page.
2. Each page is split into chunks of 1,000 characters, overlapping by 200.
3. Chunks are embedded in batches of 50.
4. Text, page number and embedding are saved in MySQL.

**Question**
1. The question is embedded.
2. Java compares it with every chunk of that document using cosine similarity.
3. The 5 closest chunks are sent to the model, which is told to answer only from them.
4. The answer is returned with the retrieved page numbers.

**Summary, quiz and flashcards** use the first 30 chunks, so long documents are only partly covered.

## Project structure
```
src/main/java/com/smriti/
  SmritiApplication.java   application entry point
  ApiController.java       REST endpoints and input errors
  RagService.java          chunking, storage, retrieval, prompts
  AiClient.java            calls to the Gemini API
src/main/resources/
  application.properties   configuration
  schema.sql               database table
  static/index.html        React interface
```

## Database
One table, `chunks`: `id`, `doc_id`, `page`, `content`, `embedding` (JSON). `doc_id` is indexed.

## API
| Method | Endpoint | Body | Returns |
|---|---|---|---|
| POST | `/api/documents` | form field `file` | `docId` |
| POST | `/api/ask` | `{"docId": "...", "question": "..."}` | `answer`, `pages` |
| POST | `/api/study` | `{"docId": "...", "type": "summary"}` | `answer` |

`type` can be `summary`, `quiz` or `flashcards`.

## Getting started
You need Java 17+, Maven, MySQL 8 and a Gemini API key from Google AI Studio.

macOS or Linux:

    export GEMINI_API_KEY=your_key
    export DB_PASSWORD=your_mysql_password
    mvn spring-boot:run

Windows PowerShell:

    $env:GEMINI_API_KEY="your_key"
    $env:DB_PASSWORD="your_mysql_password"
    mvn spring-boot:run

Open https://smriti-recall.vercel.app/. The database and table are created automatically if your MySQL user has permission.

## Configuration
| Variable | Default |
|---|---|
| `GEMINI_API_KEY` | required |
| `DB_URL` | local `smriti` database |
| `DB_USER` | `root` |
| `DB_PASSWORD` | empty |
| `CHAT_MODEL` | `gemini-4-hydrogen` |
| `EMBED_MODEL` | `gemini-embedding-001` |
| `PORT` | `8080` |

## Design decisions
- **Similarity in Java:** simple and easy to follow, with no vector database. It slows down as documents grow.
- **Overlapping chunks:** reduces the chance of losing an idea at a boundary.
- **Plain REST client:** keeps the AI requests visible in one class.

## Limitations
- No login. Anyone with access to the app can use your API quota.
- Scanned (image-only) PDFs are not supported.
- Refreshing the page loses the current document selection.
- AI errors such as rate limits show only a general failure message.

## Future improvements
- Spring Security with JWT
- Document list and chat history
- Voice input
- A vector database for larger collections
