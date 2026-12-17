# Tribal Wars Lan - Private Server

A modern, local, clone of **Tribal Wars**, built from scratch with Java and React.

> Not affiliated with or published by InnoGames.

## Help Wanted
I'm currently maintaining the project largely on my own. 

Whether you're interested in:

- Fixing bugs and investigating reported issues
- Implementing new features
- Reviewing pull requests
- Testing changes and reporting feedback

Any contribution is appreciated, big or small.

If you're interested in becoming more involved in the project, feel free to pick up an open issue, submit a pull request, or reach out in Discussions.

## The World

TribalWars Lan recreates the classic Tribal Wars experience as a persistent, singleplayer world.

Multiple worlds can run side by side, each with its own speed and population. AI-controlled villages and tribes develop, recruit armies, scout, farm, retaliate and conquer on their own. Wars can start, villages can change hands, and the world continues to evolve even when no human player is online.

The game follows the original Tribal Wars systems and mechanics as closely as practical / possible, while the implementation itself is built entirely from scratch.

## Screenshots

| Village                                           | Map                                      |
| ------------------------------------------------- | ---------------------------------------- |
| ![Village overview](docs/screenshots/village.jpg) | ![Map](docs/screenshots/map.jpg)         |
| **Rally point**                                   | **Ranking**                              |
| ![Rally point](docs/screenshots/rally-point.jpg)  | ![Ranking](docs/screenshots/ranking.jpg) |
| **Battle report**                                 | **Tribe forum**                          |
| ![Battle report](docs/screenshots/battle-report.jpg) | ![Tribe forum](docs/screenshots/tribe-forum.jpg) |
| **Farm assistant**                                | **Market**                               |
| ![Farm assistant](docs/screenshots/farm-assistant.jpg) | ![Market](docs/screenshots/market.jpg) |

![Admin panel](docs/screenshots/admin.png)

## Features

* Multiple worlds running independently at different speeds
* Accounts with multiple villages
* Village development and resource management
* Building and technology progression
* Recruitment, scouting and combat
* Noblemen and conquest through loyalty
* AI-controlled NPC villages and tribes
* NPCs that build, recruit, scout, farm, retaliate and conquer
* Tribes with diplomacy, forums, wars and member support
* In-game mail and messaging
* Player-to-player market
* Achievements
* Paladin
* Day and night cycle
* Live browser updates using Server-Sent Events
* Administration panel for managing worlds, NPCs, accounts and barbarian villages

Game mechanics, values and systems are matched to the original Tribal Wars wherever possible.

## Technology

### Backend

* Java 21
* Spring Boot
* Gradle
* H2

Game state is stored in a local H2 file database. No external services or database servers are required.

### Frontend

* React
* Vite

The frontend uses the original game's CSS and mirrors its rendered markup to reproduce the classic Tribal Wars interface as closely as possible.

## Project Structure

```text
tribalwars/
├── backend/       # Java / Spring Boot game server
├── frontend/      # React / Vite client
└── docker-compose.yml
```

## Run with Docker

```bash
docker run -d --name twlan2 -p 8080:8080 -v twlan2:/data --restart unless-stopped ghcr.io/wklnd/tribalwars
```

Open **http://localhost:8080**. The first account you register becomes the admin. The world is saved in the `twlan2` volume; back it up before updating (`docker pull ghcr.io/wklnd/tribalwars`, then recreate the container with the same volume).

`-p 8080:8080` lets others on your LAN join. To keep it to your own computer use `-p 127.0.0.1:8080:8080`. Don't expose it to the internet.

## Running Locally

Start the backend:

```bash
cd backend
./gradlew bootRun
```

Start the frontend:

```bash
cd frontend
npm install
npm run dev
```

Then open:

**http://localhost:5173**

Game state is persisted in:

```text
backend/data/
```

This directory contains the actual world save. Back it up before modifying or removing it.

## Self-Hosting

Tribal Wars Lan can be deployed using Docker Compose:

```bash
docker compose up --build
```

The Compose setup builds the Java backend and React frontend, with the frontend served through nginx.

The project is intended for personal and private use.

## Special Thanks
- Elliandr
- EmboxCopilotAccount
- ToMattBan


**Note: Hosting this on a publicly accessible server is strongly discouraged and is not something we recommend.**
