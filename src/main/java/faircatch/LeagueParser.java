// Turns downloaded league information into readable team and NFL player summaries.

package faircatch;

import java.util.HashMap;
import java.util.Map;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

public class LeagueParser {
    private static final ObjectMapper mapper = new ObjectMapper();

    public static String summarize(
            String leagueJson,
            String rostersJson,
            String usersJson,
            JsonNode players
    ) {
        try {
            JsonNode league = mapper.readTree(leagueJson);
            JsonNode rosters = mapper.readTree(rostersJson);
            JsonNode users = mapper.readTree(usersJson);

            if (league == null || !league.isObject()
                    || rosters == null || !rosters.isArray()
                    || users == null || !users.isArray()
                    || players == null || !players.isObject()) {
                throw new IllegalStateException(
                        "Sleeper returned an unexpected data format."
                );
            }

            Map<String, JsonNode> managers = managersById(users);

            StringBuilder result = new StringBuilder();

            result.append("League: ")
                    .append(league.path("name").asText("Unnamed league"))
                    .append("\nSeason: ")
                    .append(league.path("season").asText("Unknown"))
                    .append("\nTeams: ")
                    .append(rosters.size())
                    .append("\n\n");

            for (JsonNode roster : rosters) {
                appendRoster(result, roster, managers, players);
            }

            return result.toString();

        } catch (JsonProcessingException error) {
            throw new IllegalStateException(
                    "Could not read the league data.",
                    error
            );
        }
    }

    static Map<String, JsonNode> managersById(JsonNode users) {
        Map<String, JsonNode> managers = new HashMap<>();

        for (JsonNode user : users) {
            String userId = user.path("user_id").asText("");

            if (!userId.isBlank()) {
                managers.put(userId, user);
            }
        }

        return managers;
    }

    static String managerName(JsonNode manager) {
        return manager == null
                ? "No manager listed"
                : manager.path("display_name").asText("Unknown manager");
    }

    static String teamName(JsonNode manager, String defaultName) {
        if (manager == null) {
            return defaultName;
        }

        String customName = manager.path("metadata").path("team_name").asText("");

        return customName.isBlank()
                ? managerName(manager) + "'s team"
                : customName;
    }

    private static void appendRoster(
            StringBuilder summary,
            JsonNode roster,
            Map<String, JsonNode> managers,
            JsonNode players
    ) {
        JsonNode manager = managers.get(roster.path("owner_id").asText(""));
        String defaultName = "Team " + roster.path("roster_id").asText("?");
        JsonNode rosterPlayers = roster.path("players");

        summary.append(teamName(manager, defaultName))
                .append("\nManager: ")
                .append(managerName(manager))
                .append("\nPlayers: ")
                .append(rosterPlayers.size())
                .append("\n");

        for (JsonNode playerId : rosterPlayers) {
            summary.append("  - ")
                    .append(describePlayer(players, playerId.asText()))
                    .append("\n");
        }

        summary.append("\n");
    }

    public static String describePlayer(
            JsonNode players,
            String playerId
    ) {
        JsonNode player = players.path(playerId);

        String name = player.path("full_name").asText("");

        if (name.isBlank()) {
            name = (
                    player.path("first_name").asText("")
                    + " "
                    + player.path("last_name").asText("")
            ).trim();
        }

        if (name.isBlank()) {
            name = player.path("name").asText("");
        }

        if (name.isBlank()) {
            name = "Unknown player [" + playerId + "]";
        }

        String position = player.path("position").asText("?");
        String team = player.path("team").asText("FA");

        return name + " | " + position + " | " + team;
    }
}
