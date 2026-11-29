// Stores which two teams are exchanging players and which NFL player each team sends.

package faircatch;

public record TradeSelection(
        int firstRosterId,
        String firstPlayerId,
        int secondRosterId,
        String secondPlayerId
) {
}
