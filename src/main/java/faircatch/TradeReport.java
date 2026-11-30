// Explains how a player exchange changes each team's predicted score and selected players.

package faircatch;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

public class TradeReport {
    private static final ObjectMapper mapper = new ObjectMapper();

    public static String format(
            TradeAnalyzer.Result analysis,
            TradeSelection trade,
            String rostersJson,
            String usersJson,
            JsonNode players,
            int week,
            String scoringName
    ) {
        Map<Integer, String> names = teamNames(rostersJson, usersJson);

        String firstName = names.getOrDefault(
                trade.firstRosterId(), "Team A"
        );

        String secondName = names.getOrDefault(
                trade.secondRosterId(), "Team B"
        );

        StringBuilder report = new StringBuilder();

        report.append("TRADE LINEUP IMPACT\n")
                .append("Week ")
                .append(week)
                .append(" | ")
                .append(scoringName)
                .append(" preset\n")
                .append("Custom league scoring adjustments are not applied.\n\n");

        report.append(firstName)
                .append(" sends:\n")
                .append(LeagueParser.describePlayer(
                        players, trade.firstPlayerId()
                ))
                .append("\n\n")
                .append(secondName)
                .append(" sends:\n")
                .append(LeagueParser.describePlayer(
                        players, trade.secondPlayerId()
                ))
                .append("\n\n");

        report.append(teamSection(
                "TEAM A - " + firstName,
                analysis.firstTeam(),
                players
        ));

        report.append("\n");

        report.append(teamSection(
                "TEAM B - " + secondName,
                analysis.secondTeam(),
                players
        ));

        return report.toString();
    }

    private static String teamSection(
            String name,
            TradeAnalyzer.TeamImpact impact,
            JsonNode players
    ) {
        List<LineupOptimizer.Starter> entered = playersOnlyIn(
                impact.after(), impact.before()
        );
        List<LineupOptimizer.Starter> left = playersOnlyIn(
                impact.before(), impact.after()
        );

        StringBuilder section = new StringBuilder();

        section.append(name)
                .append("\n")
                .append(projectionWarning(impact.missingProjectionIds(), players))
                .append(String.format(
                        Locale.ROOT,
                        "Before: %.2f%nAfter: %.2f%nChange: %+.2f%n%n",
                        impact.before().totalPoints(),
                        impact.after().totalPoints(),
                        impact.change()
                ));

        appendLineupChanges(section, entered, left, players);

        section.append("\nBEFORE TRADE\n")
                .append(lineupText(impact.before(), players))
                .append("\nAFTER TRADE\n")
                .append(lineupText(impact.after(), players))
                .append("\n");

        return section.toString();
    }

    static String projectionWarning(List<String> missingPlayerIds, JsonNode players) {
        if (missingPlayerIds.isEmpty()) {
            return "";
        }

        // Keep this beside the totals so limited projection coverage is visible
        // before someone interprets the point difference as a full comparison.
        StringBuilder warning = new StringBuilder(
                "PROJECTION NOTICE\n"
                + "Lineups use only players with available projections.\n"
                + "Excluded players:\n"
        );

        for (String playerId : missingPlayerIds) {
            warning.append("  ")
                    .append(LeagueParser.describePlayer(players, playerId))
                    .append("\n");
        }

        return warning.append("\n").toString();
    }

    private static List<LineupOptimizer.Starter> playersOnlyIn(
            LineupOptimizer.Result lineup,
            LineupOptimizer.Result otherLineup
    ) {
        Map<String, LineupOptimizer.Starter> otherPlayers = byPlayerId(otherLineup);

        // Compare player IDs so moving between RB and FLEX does not count
        // as a player entering or leaving the starting lineup.
        return lineup.starters().stream()
                .filter(player -> !otherPlayers.containsKey(player.playerId()))
                .toList();
    }

    private static void appendLineupChanges(
            StringBuilder section,
            List<LineupOptimizer.Starter> entered,
            List<LineupOptimizer.Starter> left,
            JsonNode players
    ) {
        if (entered.isEmpty() && left.isEmpty()) {
            section.append(
                    "The same players remain in the best starting lineup.\n"
            );
            return;
        }

        appendChanges(section, "Entered the starting lineup", entered, players);
        appendChanges(section, "Left the starting lineup", left, players);

        double addedPoints = entered.stream()
                .mapToDouble(LineupOptimizer.Starter::points)
                .sum();
        double removedPoints = left.stream()
                .mapToDouble(LineupOptimizer.Starter::points)
                .sum();

        section.append(String.format(
                Locale.ROOT,
                "Entering starter points: %.2f%n"
                + "Leaving starter points: %.2f%n",
                addedPoints,
                removedPoints
        ));
    }

    private static void appendChanges(
            StringBuilder report,
            String title,
            List<LineupOptimizer.Starter> changes,
            JsonNode players
    ) {
        report.append(title).append(":\n");

        if (changes.isEmpty()) {
            report.append("  None\n\n");
            return;
        }

        for (LineupOptimizer.Starter starter : changes) {
            report.append("  ")
                    .append(starterText(starter, players))
                    .append("\n");
        }

        report.append("\n");
    }

    static String lineupText(
            LineupOptimizer.Result lineup,
            JsonNode players
    ) {
        StringBuilder text = new StringBuilder();

        for (LineupOptimizer.Starter starter : lineup.starters()) {
            text.append(starterText(starter, players))
                    .append("\n");
        }

        return text.toString();
    }

    private static String starterText(
            LineupOptimizer.Starter starter,
            JsonNode players
    ) {
        return starter.slot() + ": "
                + LeagueParser.describePlayer(players, starter.playerId())
                + String.format(Locale.ROOT, " | %.2f", starter.points());
    }

    private static Map<String, LineupOptimizer.Starter> byPlayerId(
            LineupOptimizer.Result lineup
    ) {
        Map<String, LineupOptimizer.Starter> players = new HashMap<>();

        for (LineupOptimizer.Starter starter : lineup.starters()) {
            players.put(starter.playerId(), starter);
        }

        return players;
    }

    private static Map<Integer, String> teamNames(
            String rostersJson,
            String usersJson
    ) {
        try {
            JsonNode rosters = mapper.readTree(rostersJson);
            JsonNode users = mapper.readTree(usersJson);

            if (rosters == null || !rosters.isArray()
                    || users == null || !users.isArray()) {
                throw new IllegalArgumentException(
                        "Invalid team information."
                );
            }

            Map<String, JsonNode> managers = LeagueParser.managersById(users);

            Map<Integer, String> names = new HashMap<>();

            for (JsonNode roster : rosters) {
                int rosterId = roster.path("roster_id").asInt(-1);
                String name = "Team " + rosterId;

                JsonNode manager = managers.get(
                        roster.path("owner_id").asText("")
                );

                if (manager != null) {
                    String displayName = manager.path("display_name")
                            .asText("");

                    String customName = manager.path("metadata")
                            .path("team_name")
                            .asText("");

                    if (!customName.isBlank()) {
                        name = customName;
                    } else if (!displayName.isBlank()) {
                        name = displayName + "'s team";
                    }

                    if (!displayName.isBlank()) {
                        name += " (" + displayName + ")";
                    }
                }

                names.put(rosterId, name);
            }

            return names;

        } catch (JsonProcessingException error) {
            throw new IllegalArgumentException(
                    "Could not read team names.", error
            );
        }
    }
}
