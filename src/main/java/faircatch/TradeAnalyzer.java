// Calculates how exchanging NFL players changes the predicted scores of two users' teams.

package faircatch;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

public class TradeAnalyzer {
    private static final ObjectMapper mapper = new ObjectMapper();

    public record TeamImpact(
            int rosterId,
            LineupOptimizer.Result before,
            LineupOptimizer.Result after,
            List<String> missingProjectionIds
    ) {
        public TeamImpact {
            missingProjectionIds = List.copyOf(missingProjectionIds);
        }

        public double change() {
            double difference = after.totalPoints() - before.totalPoints();

            // Hide floating-point noise that could display a zero change as -0.00.
            return Math.abs(difference) < 1e-9 ? 0 : difference;
        }
    }

    public record Result(
            TeamImpact firstTeam,
            TeamImpact secondTeam
    ) {
    }

    public static Result analyze(
            String leagueJson,
            String rostersJson,
            JsonNode players,
            Map<String, Projection> projections,
            TradeSelection trade,
            int week
    ) {
        String changedRosters = simulate(rostersJson, trade);
        validateTradedProjections(trade, projections, players);

        LineupReader.RosterLineup firstBefore = LineupReader.forRoster(
                leagueJson,
                rostersJson,
                trade.firstRosterId(),
                players,
                projections,
                week
        );

        LineupReader.RosterLineup secondBefore = LineupReader.forRoster(
                leagueJson,
                rostersJson,
                trade.secondRosterId(),
                players,
                projections,
                week
        );

        LineupReader.RosterLineup firstAfter = LineupReader.forRoster(
                leagueJson,
                changedRosters,
                trade.firstRosterId(),
                players,
                projections,
                week
        );

        LineupReader.RosterLineup secondAfter = LineupReader.forRoster(
                leagueJson,
                changedRosters,
                trade.secondRosterId(),
                players,
                projections,
                week
        );

        return new Result(
                teamImpact(trade.firstRosterId(), firstBefore, firstAfter),
                teamImpact(trade.secondRosterId(), secondBefore, secondAfter)
        );
    }

    private static TeamImpact teamImpact(
            int rosterId,
            LineupReader.RosterLineup before,
            LineupReader.RosterLineup after
    ) {
        Set<String> missingIds = new LinkedHashSet<>(before.missingProjectionIds());
        missingIds.addAll(after.missingProjectionIds());

        return new TeamImpact(
                rosterId, before.lineup(), after.lineup(), List.copyOf(missingIds)
        );
    }

    private static void validateTradedProjections(
            TradeSelection trade,
            Map<String, Projection> projections,
            JsonNode players
    ) {
        List<String> missingPlayers = new ArrayList<>();

        for (String playerId : List.of(trade.firstPlayerId(), trade.secondPlayerId())) {
            if (projections.get(playerId) == null) {
                missingPlayers.add(LeagueParser.describePlayer(players, playerId));
            }
        }

        // Omitting an unprojected traded player would turn an unknown forecast
        // into an apparent gain or loss, even when other starters can be filled.
        if (!missingPlayers.isEmpty()) {
            throw new IllegalArgumentException(
                    "Cannot analyze this trade because a selected player has no projection:\n"
                    + String.join("\n", missingPlayers)
                    + "\nChoose different players or load projections for another week."
            );
        }
    }

    public static String simulate(
            String rostersJson,
            TradeSelection trade
    ) {
        validateSelection(trade);

        try {
            JsonNode original = mapper.readTree(rostersJson);

            if (original == null || !original.isArray()) {
                throw new IllegalArgumentException(
                        "Invalid roster information."
                );
            }

            // Each proposal starts from the loaded roster snapshot. Simulating
            // one trade must not affect the next proposal or its baseline.
            ArrayNode changed = ((ArrayNode) original).deepCopy();

            ObjectNode first = findRoster(
                    changed, trade.firstRosterId()
            );

            ObjectNode second = findRoster(
                    changed, trade.secondRosterId()
            );

            validatePlayers(first, second, trade);

            exchange(
                    first,
                    trade.firstPlayerId(),
                    trade.secondPlayerId()
            );

            exchange(
                    second,
                    trade.secondPlayerId(),
                    trade.firstPlayerId()
            );

            return changed.toString();

        } catch (JsonProcessingException error) {
            throw new IllegalArgumentException(
                    "Could not read roster information.", error
            );
        }
    }

    private static void validatePlayers(
            ObjectNode firstRoster,
            ObjectNode secondRoster,
            TradeSelection trade
    ) {
        Set<String> firstPlayers = ownedPlayers(firstRoster);
        Set<String> secondPlayers = ownedPlayers(secondRoster);

        if (!firstPlayers.contains(trade.firstPlayerId())
                || !secondPlayers.contains(trade.secondPlayerId())) {
            throw new IllegalArgumentException(
                    "A selected player does not belong to that team."
            );
        }

        if (firstPlayers.contains(trade.secondPlayerId())
                || secondPlayers.contains(trade.firstPlayerId())) {
            throw new IllegalArgumentException(
                    "A receiving team already owns the incoming player."
            );
        }

        // IR and taxi transfers need destination eligibility and capacity rules.
        // Reject them rather than inventing a legal placement in this simulation.
        if (isStashed(firstRoster, trade.firstPlayerId())
                || isStashed(secondRoster, trade.secondPlayerId())) {
            throw new IllegalArgumentException(
                    "This version supports trades between starters "
                    + "and bench players. IR and taxi trades "
                    + "need additional roster-placement rules."
            );
        }
    }

    private static void validateSelection(TradeSelection trade) {
        if (trade == null) {
            throw new IllegalArgumentException("Choose a trade first.");
        }

        if (trade.firstRosterId() < 1
                || trade.secondRosterId() < 1
                || trade.firstRosterId() == trade.secondRosterId()) {
            throw new IllegalArgumentException(
                    "Choose two different teams."
            );
        }

        if (trade.firstPlayerId() == null
                || trade.secondPlayerId() == null
                || trade.firstPlayerId().isBlank()
                || trade.secondPlayerId().isBlank()
                || trade.firstPlayerId().equals(trade.secondPlayerId())) {
            throw new IllegalArgumentException(
                    "Choose two different players."
            );
        }
    }

    private static ObjectNode findRoster(
            ArrayNode rosters,
            int rosterId
    ) {
        ObjectNode found = null;

        for (JsonNode roster : rosters) {
            if (!roster.isObject()) {
                throw new IllegalArgumentException(
                        "Invalid roster information."
                );
            }

            if (roster.path("roster_id").asInt(-1) == rosterId) {
                if (found != null) {
                    throw new IllegalArgumentException(
                            "Duplicate roster ID: " + rosterId
                    );
                }

                found = (ObjectNode) roster;
            }
        }

        if (found == null) {
            throw new IllegalArgumentException(
                    "Team was not found: " + rosterId
            );
        }

        return found;
    }

    private static Set<String> ownedPlayers(ObjectNode roster) {
        JsonNode playerList = roster.path("players");

        if (!playerList.isArray()) {
            throw new IllegalArgumentException(
                    "A selected team has no player list."
            );
        }

        Set<String> ids = new HashSet<>();

        for (JsonNode player : playerList) {
            String id = player.asText("");

            if (id.isBlank() || !ids.add(id)) {
                throw new IllegalArgumentException(
                        "A roster contains a missing or duplicate player ID."
                );
            }
        }

        return ids;
    }

    private static boolean isStashed(
            ObjectNode roster,
            String playerId
    ) {
        for (String field : List.of("reserve", "taxi")) {
            for (JsonNode id : roster.path(field)) {
                if (playerId.equals(id.asText())) {
                    return true;
                }
            }
        }

        return false;
    }

    private static void exchange(
            ObjectNode roster,
            String outgoing,
            String incoming
    ) {
        ArrayNode replacement = mapper.createArrayNode();

        for (JsonNode player : roster.path("players")) {
            String id = player.asText();

            replacement.add(
                    id.equals(outgoing) ? incoming : id
            );
        }

        roster.set("players", replacement);

        // Saved starters refer to the pre-trade roster. Discard that assignment
        // so only a lineup rebuilt from the simulated roster is considered.
        roster.remove("starters");
    }
}
