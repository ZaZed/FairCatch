# Fair Catch

Fair Catch is a Java desktop app that analyzes fantasy football trades using Sleeper rosters and weekly player projections. You can optimize lineups, propose trade changes and see how those changes effect each team’s best projected starting lineup.

To download and launch the app, start with [Setup and Running](#setup-and-running).

## Some Fantasy Football Notes

If you have found yourself in this markdown file not knowing what Fantasy football is or what this project is about reading this section may be extremely helpful:

Fantasy football is a game where people build virtual teams using real NFL players. Their teams earn points from what those players do in actual games, such as gaining yards or scoring touchdowns. A league is a group of people competing (against each other) under the same rules.

Sleeper is a fantasy sports app where people create leagues, build teams of real NFL players, set weekly lineups, and trade players with other managers. Fair Catch is built around Sleeper because its public API provides league information, rosters, and player details without requiring an API token, and is free for noncommercial use. This allows Fair Catch to load a league using its ID and analyze hypothetical trades using the teams’ actual players and starting positions. Connecting directly to Sleeper makes the app useful for existing leagues and saves users from entering their rosters manually.

My fantasy football league is also run through sleeper so it was a good choice for me personally.

**Rosters and lineups:** Your roster includes everyone on your team. Your starting lineup contains the players whose points count that week. Bench players remain on your roster, but their points only count if you put them in the starting lineup.

**Positions:** QB means quarterback, RB means running back, WR means wide receiver, TE means tight end, K means kicker, and DEF represents an NFL team's defense. A FLEX position can use an RB, WR, or TE. A SUPER_FLEX position can also use a QB.

**Scoring:** Standard scoring gives no extra points just for catching a pass. Half PPR adds 0.5 points per catch, and PPR adds 1 point per catch. Leagues can customize other scoring rules, but Fair Catch currently uses the selected scoring preset without custom league adjustments.

**Projections and bye weeks:** A projection is an estimate of how many points a player will score in a particular week. Actual results can differ. A bye week is a week when a player's NFL team has no game.

**Trades:** A trade exchanges players between two fantasy teams. The players stay on their real NFL teams. Fair Catch checks each team's best starting lineup after an exchange, including possible bench replacements, to show how the trade affects the points that would count.

## Project Goal

A player’s value to a team depends on its starting positions, roster needs, and available bench replacements. Fair Catch helps managers understand a trade by comparing both teams’ strongest legal lineups before and after the exchange.

## How It Works

Fair Catch connects to a Sleeper league, loads its teams and player projections, and compares the effect of a proposed player exchange on both teams.

1. The user enters a league ID and chooses a week and scoring preset.
2. The app downloads league details, rosters, player information, and weekly projections from Sleeper as JSON.
3. It checks that the selected players belong to the selected teams and that the information needed to calculate their lineups is available.
4. It finds each team's best legal starting lineup, exchanges the selected players in temporary roster copies, and calculates the best lineups again.
5. The results show each team's projected total before and after the trade, the point difference, and which players enter or leave the starting lineup.

Bench replacements and position requirements are included in the comparison. The trade only changes temporary copies inside Fair Catch; the actual Sleeper rosters remain unchanged.

![Fair Catch system diagram showing Sleeper data loading, validation, trade simulation, lineup optimization, and results](docs/System%20Diagram.drawio.png)

## MVP Scope

The current version supports one for one player trades for a single regular-season week.

Notable features include: 

- Load league information, teams, managers, and players using a Sleeper league ID.

- Fetch weekly projections directly from Sleeper.

- Select Standard, Half PPR, or PPR scoring.

- Choose two teams and one player from each using a Java Swing interface.

- Preview the proposed trade.

- Find each team’s best starting lineup among players with available projections, including supported FLEX positions.

- Simulate the trade using copies of the loaded rosters.

- Display before and after totals, point differences, and players entering or leaving the starting lineup.

- Report invalid selections, missing projections, and lineups that cannot be filled.

All trades are hypothetical. Fair Catch does not submit trades or change rosters on Sleeper.

## Setup and Running

### 1. Install the required tools

Use a computer with a graphical desktop and an internet connection. Fair Catch opens a Java Swing window.

- **Git (for cloning):** Follow the [Git installation instructions](https://git-scm.com/install/) for your operating system. You can also use the ZIP download option in step 3 without Git.
- **JDK 21 or newer:** Install a Java Development Kit, such as [Eclipse Temurin](https://adoptium.net/installation/). A JDK includes the compiler needed to build the project.
- **Apache Maven:** Follow the [Maven installation instructions](https://maven.apache.org/install.html). Use the current stable binary distribution and add its `bin` folder to your `PATH` as described in the guide.

To analyze a live trade, you also need a numeric Sleeper NFL league ID with rosters and available weekly projections. You do not need an API token or a CSV file. An IDE is optional.

### 2. Check your installation

Open a new terminal after installing the tools and run:

```bash
git --version
java --version
javac --version
mvn --version
```

Each required command should print version information. You can skip `git --version` when using the ZIP download option. Java and `javac` must be version 21 or newer. The Java version shown by Maven must also be 21 or newer. If Maven uses an older Java version, update `JAVA_HOME` to point to the newer JDK, following the Maven installation guide.

### 3. Download the project

**Clone with Git:** Open a terminal in the folder where you want to keep the project, then run:

```bash
git clone https://github.com/ZaZed/FairCatch.git
cd FairCatch
```

The project folder contains the Maven build file, `pom.xml`.

**Download a ZIP:** You can also [download the source ZIP](https://github.com/ZaZed/FairCatch/archive/refs/heads/main.zip). Extract it, then open a terminal inside the extracted `FairCatch-main` folder. Make sure this is the folder containing `pom.xml`, then continue with step 4. The ZIP contains source code; launch it with Maven using the command below.

### 4. Build and launch Fair Catch

From the project folder, run:

```bash
mvn compile exec:java
```

Maven downloads the required libraries and build tools, compiles the source, and opens the **Fair Catch** window. The first launch may take longer while dependencies download. Jackson is installed automatically through Maven.

Keep the terminal open while using the app. Close the Fair Catch window to exit. To launch it again, run the same command from the project folder.

### 5. Load a league and analyze a trade

You can use my Sleeper league as an example. Copy this number into **League ID**:

```text
1401369120770953216
```

1. Find your league ID in its Sleeper web address. Enter only the numeric ID in **League ID** and click **Load League**.
2. Choose a regular-season week from **1 to 18**. The season comes from the loaded league.
3. Choose **Standard**, **Half PPR**, or **PPR** scoring.
4. Click **Load Projections**. Use a week for which Sleeper has projection data.
5. Select two different teams and one player from each team.
6. Click **Preview Trade** to review the exchange, or **Best Lineups** to see the teams' starting lineups before the trade.
7. Click **Analyze Trade** to display the comparison.

Results appear in the window, not in the terminal. Changing the week or scoring preset clears the projections, so load them again before analyzing another scenario.

Players without projections are left out and listed in a notice beside the results. Best Lineups and Analyze Trade can still calculate when the remaining projected players can fill every starting position. Both players being traded must have projections; otherwise that trade cannot be evaluated. A genuine projection of zero points remains valid.

Invalid player selections and lineups that cannot be filled are reported in the app. The current version does not support custom league scoring, IDP positions, or trades involving IR or taxi players.

### Common setup problems

| Problem | What to check |
| --- | --- |
| A command is not found or recognized | Install the corresponding tool, add its executable folder to `PATH`, and open a new terminal. |
| `release version 21 not supported` | Run `mvn --version` and check that Maven uses JDK 21 or newer. Update `JAVA_HOME` if necessary. |
| Maven says a project or POM is missing | Run the command from the extracted or cloned project folder containing `pom.xml`. |
| The window cannot open in an online terminal or server session | Run the app in a graphical desktop session so Java Swing can display its window. |
| The app reports missing league data or projections | Check the numeric league ID and selected week. Missing roster forecasts are listed and skipped. Analysis needs enough projected players to fill the starting positions, plus forecasts for both traded players. |

### Example Run

After launching the app with `mvn compile exec:java`, the window initially displays:

```text
Enter your league ID, then click Load League.
```

The worked example below uses sample teams with one starting RB and one starting WR. These sample names and projections were supplied directly to the current trade calculation and reporting code. The live GUI uses your Sleeper league ID and fetched projections.

**Example input:** Week **1**, **PPR** scoring. The **Blue Owls** send **Blue RB 1** to the **Gold Foxes** in exchange for **Gold WR 1**.

| Team | Player | Position | Projected points | Before trade |
| --- | --- | --- | --- | --- |
| Blue Owls | Blue RB 1 | RB | 20.00 | Starter |
| Blue Owls | Blue WR | WR | 10.00 | Starter |
| Blue Owls | Blue RB 2 | RB | 18.00 | Bench |
| Gold Foxes | Gold RB | RB | 8.00 | Starter |
| Gold Foxes | Gold WR 1 | WR | 18.00 | Starter |
| Gold Foxes | Gold WR 2 | WR | 16.00 | Bench |

**Example output:** Selected lines from the generated report are shown below. The omitted portions list the traded players and the full lineup changes.

```text
TRADE LINEUP IMPACT
Week 1 | PPR preset
Custom league scoring adjustments are not applied.

...

TEAM A - Blue Owls (Blue Manager)
Before: 30.00
After: 36.00
Change: +6.00

...

TEAM B - Gold Foxes (Gold Manager)
Before: 26.00
After: 36.00
Change: +10.00

...
```

The Blue Owls start their bench RB and the incoming WR, improving from 30 to 36 points. The Gold Foxes start the incoming RB and their bench WR, improving from 26 to 36 points. This shows why the whole starting lineup matters when comparing a trade.

## Roadmap

Checked items are implemented. Unchecked items are future plans.

### Completed

- [x] Set up the Java project and Maven build.
- [x] Create the Swing desktop interface and separate the code into focused classes.
- [x] Load Sleeper league details, teams, managers, and player information, with a local player cache.
- [x] Fetch weekly projections and support Standard, Half PPR, and PPR presets.
- [x] Add team and player selection with a trade preview.
- [x] Find the best legal starting lineups, including supported FLEX positions.
- [x] Simulate one for one trades and report both teams' totals and lineup changes.

### Future Plans

- [ ] Compare trades across multiple weeks, accounting for bye weeks and player availability.
- [ ] Support two for one trades, required player drops, and selected replacement pickups.
- [ ] Add a documented projection provider and calculate custom scoring from projected player statistics.
- [ ] Evaluate bench depth by checking what happens when a starter is unavailable.
- [ ] Suggest trades that help both teams and compare multiple offers.
- [ ] Save previous analyses and export comparison reports.
- [ ] Package the app so users can launch it without installing Maven.

## Tech Stack

| Tool | Purpose |
| --- | --- |
| Java | Player and team information, lineup calculations, and trade analysis |
| Java Swing | Desktop windows, menus, file selection, and results tables |
| Java HttpClient | Requests to the Sleeper API |
| Jackson | Convert JSON responses into Java objects |
| Maven | Manage dependencies and build the project |
| Git and GitHub | Track changes and store the project |

## Data Sources

League information, rosters, managers, and player metadata come from Sleeper’s public API, which provides read only access without an API token.

Weekly projections come from a separate, undocumented Sleeper endpoint. Both sources return JSON. Because the projection endpoint is undocumented, its availability and format may change.

Player metadata is cached locally for up to 24 hours to reduce repeated downloads. CSV files are not required.

## Project Status

The core MVP is implemented. Fair Catch loads Sleeper league data and weekly projections, simulates one for one trades, and compares each team’s best starting lineup before and after the exchange.

The app currently runs through Maven and supports a single regular season week using Standard, Half PPR, or PPR scoring presets. 

More features from  the future plans list in this markdown may or may not be implemented at a later date.

## Video Walkthrough

[Watch the video walkthrough](https://drive.google.com/file/d/1bQSivCUb2jm4Fcn9SOcKYlKpG5ZCDgBf/view?usp=sharing)

