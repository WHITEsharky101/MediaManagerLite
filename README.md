# MediaManagerLite

A Spring Boot-based media library management application that integrates with qBittorrent for automated torrent downloading, file renaming, and media organization. Provides a web interface for managing media collections with support for TV series seasons, multiple audio dubs, and codec tracking.

## Features

- **Media Library Management** - Organize media content by categories, seasons, and episodes
- **qBittorrent Integration** - Automated torrent adding, file renaming, and download management
- **FFmpeg Integration** - Automatic detection of video/audio codecs and stream information
- **Library Scanning** - Scan existing media libraries to populate the database
- **Multi-language Support** - Track multiple audio dubs per season
- **Web Interface** - Thymeleaf-based UI with Bootstrap styling

## Technology Stack

| Component | Technology |
|-----------|------------|
| Language | Java 21 |
| Framework | Spring Boot 3.3.2 |
| Database | PostgreSQL |
| ORM | Hibernate/JPA |
| Template Engine | Thymeleaf |
| Build Tool | Maven |
| Media Processing | FFmpeg |
| Torrent Client | qBittorrent |

## Project Structure

```
MediaManagerLite/
├── parent/          # Parent POM with dependency management
├── domain/          # Domain entities and business logic
├── service/         # Service layer implementations
├── adapter/         # Adapters for external systems
│   ├── api/         # API clients
│   ├── controller/  # Web controllers (Spring MVC)
│   ├── dto/         # Data Transfer Objects
│   └── hibernate/   # JPA repositories
└── framework/       # Spring Boot application entry point
```

The project follows **Hexagonal Architecture** (Ports and Adapters) pattern, separating core business logic from external concerns.

## Web Endpoints

| Method | Path | Description |
|--------|------|-------------|
| GET | `/home` | Media library view |
| GET | `/scan` | Trigger library scan |
| GET | `/qbittorrent` | Torrent management page |
| POST | `/qbittorrent/add` | Add and process torrents |
| GET | `/settings` | Settings page |
| POST | `/settings/save` | Save settings |
