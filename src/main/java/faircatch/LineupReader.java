// Reads team rules and available NFL players so the app can choose who counts toward the score.

package faircatch;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

public class LineupReader {
    private static final ObjectMapper mapper = new ObjectMapper();
    private static final Set<String> NON_STARTING_SLOTS =
            Set.of("BN", "IR", "TAXI");

    public record RosterLineup(
            LineupOptimizer.Result lineup,
            List<String> missingProjectionIds
    ) {
        public RosterLineup {
            missingProjectionIds = List.copyOf(missingProjectionIds);
        }
    }

    private record RosterCandidates(
            List<LineupOptimizer.Player> availablePlayers,
            List<String> missingProjectionIds
    ) {
    }

    public static RosterLineup forRoster(
            String leagueJson,
            String rostersJson,
            int rosterId,
            JsonNode players,
            Map<String, Projection> projections,
            int week
    ) {
        try {
            JsonNode league = mapper.readTree(leagueJson);
            JsonNode rosters = mapper.readTree(rostersJson);

            if (league == null || !league.isObject()
                    || rosters == null || !rosters.isArray()
                    || players == null || !players.isObject()) {
                throw new IllegalArgumentException(
                        "Invalid league or player information."
                );
            }

            List<String> slots = readStartingSlots(league);
            JsonNode roster = findRoster(rosters, rosterId);
            RosterCandidates candidates = readCandidates(
                    roster, slots, players, projections, week
            );

            LineupOptimizer.Result lineup;

            try {
                lineup = LineupOptimizer.optimize(slots, candidates.availablePlayers());
            } catch (IllegalStateException error) {
                throw new IllegalStateException(
                        incompleteLineupMessage(slots, candidates.missingProjectionIds(), players),
                        error
                );
            }

            return new RosterLineup(lineup, candidates.missingProjectionIds());

        } catch (JsonProcessingException error) {
            throw new IllegalStateException(
                    "Could not read lineup information.", error
            );
        }
    }

    private static List<String> readStartingSlots(JsonNode league) {
        JsonNode configuredSlots = league.path("roster_positions");

        if (!configuredSlots.isArray()) {
            throw new IllegalStateException(
                    "The league's starting positions are missing."
            );
        }

        List<String> slots = new ArrayList<>();

        for (JsonNode configuredSlot : configuredSlots) {
            String slot = configuredSlot.asText()
                    .strip()
                    .toUpperCase(Locale.ROOT);

            if (!NON_STARTING_SLOTS.contains(slot)) {
                slots.add(slot);
            }
        }

        return slots;
    }

    private static JsonNode findRoster(JsonNode rosters, int rosterId) {
        JsonNode selectedRoster = null;

        for (JsonNode roster : rosters) {
            if (roster.path("roster_id").asInt(-1) == rosterId) {
                if (selectedRoster != null) {
                    throw new IllegalStateException(
                            "Duplicate roster ID: " + rosterId
                    );
                }

                selectedRoster = roster;
            }
        }

        if (selectedRoster == null) {
            throw new IllegalArgumentException("Team was not found.");
        }

        return selectedRoster;
    }

    private static Set<String> excludedPlayerIds(JsonNode roster) {
        Set<String> excluded = new HashSet<>();

        for (String field : List.of("reserve", "taxi")) {
            for (JsonNode playerId : roster.path(field)) {
                excluded.add(playerId.asText());
            }
        }

        return excluded;
    }

    private static RosterCandidates readCandidates(
            JsonNode roster,
            List<String> slots,
            JsonNode players,
            Map<String, Projection> projections,
            int week
    ) {
        Set<String> excluded = excludedPlayerIds(roster);
        Set<String> seenPlayerIds = new HashSet<>();
        List<LineupOptimizer.Player> candidates = new ArrayList<>();
        List<String> missingProjections = new ArrayList<>();

        for (JsonNode rosterPlayer : roster.path("players")) {
            String playerId = rosterPlayer.asText();

            if (!seenPlayerIds.add(playerId)) {
                throw new IllegalStateException(
                        "Duplicate roster player: " + playerId
                );
            }

            if (excluded.contains(playerId)) {
                continue;
            }

            Set<String> positions = readPositions(
                    players.path(playerId), playerId
            );
            boolean canStart = slots.stream().anyMatch(slot ->
                    LineupOptimizer.canFill(slot, positions)
            );

            if (!canStart) {
                continue;
            }

            Projection projection = projections.get(playerId);

            if (projection == null) {
                // A missing forecast must not block usable bench replacements
                // or become an invented zero. Keep its ID for the report.
                missingProjections.add(playerId);
                continue;
            }

            if (projection.week() != week) {
                throw new IllegalStateException(
                        "Projection week does not match the selected week."
                );
            }

            candidates.add(new LineupOptimizer.Player(
                    playerId, positions, projection.points()
            ));
        }

        return new RosterCandidates(
                List.copyOf(candidates), List.copyOf(missingProjections)
        );
    }

    private static String incompleteLineupMessage(
            List<String> slots,
            List<String> missingProjectionIds,
            JsonNode players
    ) {
        StringBuilder message = new StringBuilder(
                "Cannot fill every starting position using the available projections.\n"
        );
        message.append("Required positions: ")
                .append(String.join(", ", slots));

        if (!missingProjectionIds.isEmpty()) {
            message.append("\nPlayers without projections:\n");

            for (String playerId : missingProjectionIds) {
                message.append(LeagueParser.describePlayer(players, playerId))
                        .append("\n");
            }
        }

        return message.toString().stripTrailing();
    }

    private static Set<String> readPositions(JsonNode player, String playerId) {
        if (!player.isObject()) {
            throw new IllegalStateException(
                    "Missing player information for " + playerId
            );
        }

        Set<String> positions = new HashSet<>();

        for (JsonNode position : player.path("fantasy_positions")) {
            String value = position.asText("").strip();

            if (!value.isBlank()) {
                positions.add(value.toUpperCase(Locale.ROOT));
            }
        }

        String primaryPosition = player.path("position").asText("").strip();

        if (!primaryPosition.isBlank()) {
            positions.add(primaryPosition.toUpperCase(Locale.ROOT));
        }

        if (positions.isEmpty()) {
            throw new IllegalStateException(
                    "Missing position for player " + playerId
            );
        }

        return positions;
    }
}
