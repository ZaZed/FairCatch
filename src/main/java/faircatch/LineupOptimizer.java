// Chooses the allowed group of NFL players expected to earn a user's team the most points.

package faircatch;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

public class LineupOptimizer {
    private static final int MAX_STARTING_SLOTS = 16;
    private static final Map<String, Set<String>> ELIGIBILITY = Map.of(
            "QB", Set.of("QB"),
            "RB", Set.of("RB"),
            "WR", Set.of("WR"),
            "TE", Set.of("TE"),
            "K", Set.of("K"),
            "DEF", Set.of("DEF"),
            "FLEX", Set.of("RB", "WR", "TE"),
            "SUPER_FLEX", Set.of("QB", "RB", "WR", "TE"),
            "REC_FLEX", Set.of("WR", "TE"),
            "WRRB_FLEX", Set.of("WR", "RB")
    );

    public record Player(
            String id,
            Set<String> positions,
            double points
    ) {
        public Player {
            if (id == null || id.isBlank()
                    || positions == null || positions.isEmpty()
                    || !Double.isFinite(points)) {
                throw new IllegalArgumentException(
                        "Invalid player information."
                );
            }

            positions = positions.stream()
                    .map(position ->
                            position.strip().toUpperCase(Locale.ROOT)
                    )
                    .collect(Collectors.toUnmodifiableSet());
        }
    }

    public record Starter(
            String slot,
            String playerId,
            double points
    ) {
    }

    public record Result(
            List<Starter> starters,
            double totalPoints
    ) {
        public Result {
            starters = List.copyOf(starters);
        }
    }

    // Keep each path immutable: later improvements to a state must not rewrite
    // the player choices already saved for another lineup.
    private record Choice(
            Choice previous,
            int slot,
            Player player
    ) {
    }

    public static boolean canFill(
            String slot,
            Set<String> positions
    ) {
        Set<String> allowed = ELIGIBILITY.get(
                slot.strip().toUpperCase(Locale.ROOT)
        );

        if (allowed == null) {
            throw new IllegalArgumentException(
                    "Unsupported starting slot: " + slot
            );
        }

        return !Collections.disjoint(allowed, positions);
    }

    public static Result optimize(
            List<String> slots,
            List<Player> players
    ) {
        List<String> normalizedSlots = normalizeSlots(slots);

        // Keep the best total for every set of filled slots. Greedily choosing
        // the top player for FLEX can consume a player needed at a strict slot.
        int stateCount = 1 << normalizedSlots.size();
        double[] bestTotals = new double[stateCount];
        Choice[] choices = new Choice[stateCount];

        // Unreachable states must remain distinct from legal negative totals;
        // a required starter can have a negative projection, especially DEF.
        Arrays.fill(bestTotals, Double.NEGATIVE_INFINITY);
        bestTotals[0] = 0;

        Set<String> seenPlayers = new HashSet<>();

        for (Player player : players) {
            if (!seenPlayers.add(player.id())) {
                throw new IllegalArgumentException(
                        "Duplicate player: " + player.id()
                );
            }

            updateBestLineups(player, normalizedSlots, bestTotals, choices);
        }

        int fullLineup = stateCount - 1;

        if (bestTotals[fullLineup] == Double.NEGATIVE_INFINITY) {
            throw new IllegalStateException(
                    "This roster cannot fill every starting position."
            );
        }

        return rebuildLineup(
                normalizedSlots, choices[fullLineup], bestTotals[fullLineup]
        );
    }

    private static List<String> normalizeSlots(List<String> slots) {
        // The search has 2^slotCount states, so this bound keeps unusual league
        // configurations from allocating an impractically large state table.
        if (slots.isEmpty() || slots.size() > MAX_STARTING_SLOTS) {
            throw new IllegalArgumentException(
                    "This version supports 1 to 16 starting slots."
            );
        }

        List<String> normalizedSlots = slots.stream()
                .map(slot -> slot.strip().toUpperCase(Locale.ROOT))
                .toList();

        for (String slot : normalizedSlots) {
            if (!ELIGIBILITY.containsKey(slot)) {
                throw new IllegalArgumentException(
                        "Unsupported starting slot: " + slot
                );
            }
        }

        return normalizedSlots;
    }

    private static boolean[] eligibleSlots(List<String> slots, Player player) {
        boolean[] eligible = new boolean[slots.size()];

        for (int slot = 0; slot < slots.size(); slot++) {
            eligible[slot] = canFill(slots.get(slot), player.positions());
        }

        return eligible;
    }

    private static void updateBestLineups(
            Player player,
            List<String> slots,
            double[] bestTotals,
            Choice[] choices
    ) {
        boolean[] eligible = eligibleSlots(slots, player);

        // Each bit represents a filled slot. Descending masks ensure states
        // created for this player are not reused to start that player twice.
        for (int filledSlots = bestTotals.length - 1; filledSlots >= 0; filledSlots--) {
            if (bestTotals[filledSlots] == Double.NEGATIVE_INFINITY) {
                continue;
            }

            for (int slot = 0; slot < slots.size(); slot++) {
                int slotBit = 1 << slot;

                if (!eligible[slot] || (filledSlots & slotBit) != 0) {
                    continue;
                }

                int nextState = filledSlots | slotBit;
                double projectedTotal = bestTotals[filledSlots] + player.points();

                if (!Double.isFinite(projectedTotal)) {
                    throw new IllegalArgumentException(
                            "Projected lineup total is too large."
                    );
                }

                if (projectedTotal > bestTotals[nextState]) {
                    bestTotals[nextState] = projectedTotal;
                    choices[nextState] = new Choice(choices[filledSlots], slot, player);
                }
            }
        }
    }

    private static Result rebuildLineup(
            List<String> slots,
            Choice finalChoice,
            double totalPoints
    ) {
        Starter[] starters = new Starter[slots.size()];

        // Saved choices run backward. Slot indexes restore the league's
        // original position order when the result is displayed.
        for (Choice choice = finalChoice;
                choice != null;
                choice = choice.previous()) {
            starters[choice.slot()] = new Starter(
                    slots.get(choice.slot()),
                    choice.player().id(),
                    choice.player().points()
            );
        }

        return new Result(
                Arrays.asList(starters),
                totalPoints
        );
    }
}
