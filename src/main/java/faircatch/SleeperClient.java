// Downloads team details and predicted NFL player scores from Sleeper, a fantasy sports service.

package faircatch;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

public class SleeperClient {
    private static final String API_BASE_URL = "https://api.sleeper.app/v1";
    private static final String PROJECTIONS_BASE_URL =
            "https://api.sleeper.com/projections/nfl/";
    private static final long PLAYER_CACHE_MAX_AGE_MILLIS =
            Duration.ofDays(1).toMillis();

    private final HttpClient client = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    private final ObjectMapper playerMapper = new ObjectMapper();
    private final Path playerCache = Path.of(
            System.getProperty("java.io.tmpdir"),
            "faircatch-nfl-players.json"
    );

    private CompletableFuture<JsonNode> playersRequest;
    private volatile long playersLoadedAt;

    public CompletableFuture<String> getLeague(String leagueId) {
        return getJson("/league/" + leagueId);
    }

    public CompletableFuture<String> getRosters(String leagueId) {
        return getJson("/league/" + leagueId + "/rosters");
    }

    public CompletableFuture<String> getUsers(String leagueId) {
        return getJson("/league/" + leagueId + "/users");
    }

    public synchronized CompletableFuture<JsonNode> getPlayers() {
        // The full player list is large. Share in flight requests and reuse it
        // for a day; a failed request must remain retryable.
        if (playersRequest != null
                && !playersRequest.isCompletedExceptionally()
                && (!playersRequest.isDone()
                    || System.currentTimeMillis() - playersLoadedAt
                            < PLAYER_CACHE_MAX_AGE_MILLIS)) {
            return playersRequest;
        }

        playersRequest = CompletableFuture.supplyAsync(this::readCachedPlayers)
                .thenCompose(cachedPlayers -> {
                    if (cachedPlayers != null) {
                        return CompletableFuture.completedFuture(cachedPlayers);
                    }

                    return getJson("/players/nfl")
                            .thenApply(this::parseAndCachePlayers);
                });

        return playersRequest;
    }

    private JsonNode readCachedPlayers() {
        try {
            long savedAt = Files.getLastModifiedTime(playerCache).toMillis();

            if (System.currentTimeMillis() - savedAt
                    < PLAYER_CACHE_MAX_AGE_MILLIS) {
                JsonNode cachedPlayers = playerMapper.readTree(
                        Files.readString(playerCache)
                );

                if (cachedPlayers != null && cachedPlayers.isObject()) {
                    playersLoadedAt = savedAt;
                    return cachedPlayers;
                }
            }
        } catch (IOException ignored) {
            // A missing or damaged cache should fall back to a fresh download.
        }

        return null;
    }

    private JsonNode parseAndCachePlayers(String json) {
        JsonNode players;

        try {
            players = playerMapper.readTree(json);
        } catch (IOException error) {
            throw new IllegalStateException(
                    "Could not read player information.", error
            );
        }

        if (players == null || !players.isObject()) {
            throw new IllegalStateException(
                    "Sleeper returned unexpected player information."
            );
        }

        try {
            Files.writeString(playerCache, json);
        } catch (IOException ignored) {
            // Caching is optional: an unwritable temporary folder must not
            // discard an otherwise successful download.
        }

        playersLoadedAt = System.currentTimeMillis();
        return players;
    }

    private CompletableFuture<String> getJson(String path) {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(API_BASE_URL + path))
                .timeout(Duration.ofSeconds(15))
                .GET()
                .build();

        return client.sendAsync(
                request,
                HttpResponse.BodyHandlers.ofString()
        ).thenApply(response -> {
            if (response.statusCode() != 200) {
                throw new IllegalStateException(
                        "Sleeper returned HTTP " + response.statusCode()
                        + ". Check your league ID and try again."
                );
            }

            String json = response.body().trim();

            if (json.isEmpty() || json.equals("null")) {
                throw new IllegalStateException(
                        "No data found. Check your league ID."
                );
            }

            return json;
        });
    }

    public CompletableFuture<String> getProjections(int season, int week) {
        if (season < 2000 || week < 1 || week > 18) {
            return CompletableFuture.failedFuture(
                    new IllegalArgumentException("Invalid season or week.")
            );
        }

        // Projections use an undocumented endpoint, so keep that dependency
        // here rather than spreading its URL and request rules through the GUI.
        String url = PROJECTIONS_BASE_URL
                + season + "/" + week + "?season_type=regular";

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .timeout(Duration.ofSeconds(30))
                .GET()
                .build();

        return client.sendAsync(
                request,
                HttpResponse.BodyHandlers.ofString()
        ).thenApply(response -> {
            if (response.statusCode() != 200) {
                throw new IllegalStateException(
                        "Could not load projections. HTTP "
                        + response.statusCode()
                );
            }

            return response.body();
        });
    }
}
