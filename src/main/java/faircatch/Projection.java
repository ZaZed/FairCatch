// Stores the points an NFL player is expected to earn for a user's team in one week.

package faircatch;

public record Projection(
        String playerId,
        int week,
        double points
) {
}
