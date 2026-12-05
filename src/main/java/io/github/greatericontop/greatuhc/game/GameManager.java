package io.github.greatericontop.greatuhc.game;

/*
 * Copyright (C) 2023-present greateric.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty  of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

import io.github.greatericontop.greatuhc.GreatUHCMain;
import io.github.greatericontop.greatuhc.game.pregame.PreGameManager;
import io.github.greatericontop.greatuhc.modify.Modify;
import io.github.greatericontop.greatuhc.util.ChatTimes;
import io.github.greatericontop.greatuhc.util.GameUtils;
import io.github.greatericontop.greatuhc.world.MatchWorldManager;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Firework;
import org.bukkit.entity.Player;
import org.bukkit.inventory.meta.FireworkMeta;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.logging.Level;
import java.time.Duration;
import java.util.concurrent.ThreadLocalRandom;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public class GameManager {

    private final GreatUHCMain plugin;
    public GreatUHCMain getPlugin() {
        return plugin;
    }

    private final PreGameManager preGameManager;
    public PreGameManager getPreGameManager() {
        return preGameManager;
    }

    private final MatchWorldManager matchWorldManager;
    public MatchWorldManager getMatchWorldManager() {
        return matchWorldManager;
    }

    private final LobbyManager lobbyManager;
    public LobbyManager getLobbyManager() {
        return lobbyManager;
    }

    private final QueueManager queueManager;
    public QueueManager getQueueManager() {
        return queueManager;
    }

    private final OfflineBody offlineBodies;
    public OfflineBody getOfflineBodies() {
        return offlineBodies;
    }

    private GamePhase currentPhase = GamePhase.WAITING;
    public GamePhase getCurrentPhase() {
        return currentPhase;
    }

    private int ticksLeft = -1;
    public int getTicksLeft() {
        return ticksLeft;
    }

    private int phaseDuration = 0;
    /** Upper bound of countdown cells in the bossbar title. */
    private int matchId = 0;
    private int matchElapsedTicks = 0;
    /** Increments on every grace start, so callbacks from an older start can be ignored. */
    private int startupId = 0;
    /** Absolute elapsed tick at which the start freeze ends; {@link Integer#MAX_VALUE} while placing. */
    private int waitingUntilTick = -1;
    private final Set<UUID> pendingPlacements = new HashSet<>();
    private List<Modify> matchModifies = List.of();

    public World getOverworld() {
        return matchWorldManager.getOverworld();
    }

    public World getNether() {
        return matchWorldManager.getNether();
    }

    private final Set<UUID> participants = new LinkedHashSet<>();
    /** Immutable copy of {@link #participants}, safe to read from the async pre-login thread. */
    private volatile Set<UUID> participantSnapshot = Set.of();
    private final Set<UUID> eliminated = new HashSet<>();
    private final EnumSet<Modify> activeModifies = EnumSet.noneOf(Modify.class);
    private final BossBar bossBar;

    public Player[] ratedPlayers = null;
    private String winnerName = null;

    public GameManager(GreatUHCMain plugin, PreGameManager preGameManager) {
        this.plugin = plugin;
        this.preGameManager = preGameManager;
        this.matchWorldManager = new MatchWorldManager(plugin);
        this.lobbyManager = new LobbyManager(plugin);
        this.queueManager = new QueueManager(plugin, this);
        this.offlineBodies = new OfflineBody(plugin, this);
        this.bossBar = BossBar.bossBar(Component.empty(), 0.0F, BossBar.Color.WHITE, BossBar.Overlay.PROGRESS);
    }

    // ------------------------------------------------------------------- clock

    public void registerRunnable() {
        new BukkitRunnable() {
            public void run() {
                tick();
            }
        }.runTaskTimer(plugin, 1L, 1L);
    }

    private void tick() {
        switch (currentPhase) {
            case WAITING -> {
                offlineBodies.tick();
                updateBossBar();
                return;
            }
            case COUNTDOWN -> {
                ticksLeft--;
                if (ticksLeft <= 0) {
                    // A quit or kick can empty the queue after the last player-count update.
                    if (queueManager.queueSize() < queueManager.minPlayers()) {
                        queueManager.cancel();
                        return;
                    }
                    startMatch();
                    return;
                }
                if (ticksLeft % 20 == 0) {
                    queueManager.announce(ticksLeft / 20);
                }
                offlineBodies.tick();
                updateBossBar();
                return;
            }
            default -> {
            }
        }

        ticksLeft--;
        matchElapsedTicks++;
        offlineBodies.tick();
        if (currentPhase.isMatch()) {
            plugin.statsManager.tickPlayTime(participants);
        }
        if (ticksLeft <= 0) {
            switch (currentPhase) {
                case GRACE_PERIOD -> beginPvp();
                case PVP -> beginDeathmatch();
                case DEATHMATCH -> enterEnding(null);
                case ENDING -> returnToLobby();
                default -> {
                }
            }
            updateBossBar();
            return;
        }
        if (currentPhase.isMatch() && ticksLeft % 20 == 0) {
            broadcastClock(ticksLeft / 20);
        }
        if (currentPhase == GamePhase.PVP) {
            if (ticksLeft <= DeathmatchPeriod.PRELOAD_LEAD_TICKS) {
                DeathmatchPeriod.preload(this);
            }
            applyGameShortener();
        }
        if (currentPhase != GamePhase.ENDING) {
            checkWinner();
        }
        updateBossBar();
    }

    private void broadcastClock(int seconds) {
        boolean announce = false;
        boolean red = false;
        String messageKey = switch (currentPhase) {
            case GRACE_PERIOD -> "clock.pvp";
            case PVP -> "clock.deathmatch";
            default -> "clock.generic";
        };
        if (seconds == 30 || seconds == 45 || seconds == 60) {
            announce = true;
        } else if (seconds % 60 == 0) {
            int minutes = seconds / 60;
            if (minutes <= 8 || minutes % 5 == 0) {
                announce = true;
            }
            if (announce) {
                Bukkit.broadcast(plugin.i18n.tr(messageKey + ".minutes", String.valueOf(minutes)));
            }
        } else if (seconds <= 20) {
            red = true;
            announce = seconds <= 10 || seconds == 15 || seconds == 20;
        }
        if (!announce) {
            return;
        }
        for (Player player : Bukkit.getOnlinePlayers()) {
            player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 1.0F, 1.0F);
        }
        if (seconds % 60 == 0) {
            return;
        }
        Bukkit.broadcast(plugin.i18n.tr(messageKey + (red ? ".seconds_red" : ".seconds"), String.valueOf(seconds)));
    }

    /** PVP: game shortener. */
    private void applyGameShortener() {
        if (ticksLeft <= plugin.getConfig().getInt("game_shortener.decrease_to")) {
            return;
        }
        if (getAliveCount() > plugin.getConfig().getInt("game_shortener.players_left")) {
            return;
        }
        Bukkit.broadcast(plugin.i18n.tr("game.shortener"));
        for (Player player : Bukkit.getOnlinePlayers()) {
            player.playSound(player.getLocation(), Sound.ENTITY_WITHER_SPAWN, 1.0F, 1.0F);
        }
        ticksLeft = plugin.getConfig().getInt("game_shortener.decrease_to");
        phaseDuration = ticksLeft;
    }

    // ------------------------------------------------------------- phase starts

    /** Starts a match from WAITING or COUNTDOWN, or from the admin command. Returns false if one is running. */
    public boolean startMatch() {
        if (currentPhase.isRunning()) {
            return false;
        }
        List<Player> starters = new ArrayList<>(Bukkit.getOnlinePlayers());
        if (starters.isEmpty()) {
            return false;
        }
        matchId++;
        try {
            if (!matchWorldManager.adopt(matchId)) {
                matchWorldManager.create(matchId);
            }
        } catch (RuntimeException e) {
            plugin.console(Level.SEVERE, plugin.i18n.trText("console.match_worlds_failed", e.getMessage()));
            // The overworld may already exist; drop everything before going back to the lobby.
            matchWorldManager.delete();
            currentPhase = GamePhase.WAITING;
            queueManager.reset();
            return false;
        }

        participants.clear();
        eliminated.clear();
        for (Player player : starters) {
            participants.add(player.getUniqueId());
        }
        publishParticipants();
        if (plugin.teamManager != null) {
            plugin.teamManager.freeze(starters);
        }
        activeModifies.clear();
        activeModifies.addAll(plugin.modifyManager.draw());
        matchModifies = List.copyOf(activeModifies);
        matchElapsedTicks = 0;
        winnerName = null;
        pendingPlacements.clear();
        waitingUntilTick = -1;

        plugin.craftLimiter.clearMatch();
        plugin.ratingManager.clearHandicaps();
        plugin.deathmatchBlockDespawn.reset();
        DeathmatchPeriod.reset();
        plugin.lootChests.clearAll();
        plugin.statsManager.beginMatch(matchId, participants, activeModifies.stream().map(Modify::id).toList());
        plugin.modifyManager.applyMatchStart(this);
        bossBar.name(plugin.i18n.tr("bossbar.match_waiting"));

        beginGracePeriod();
        return true;
    }

    private static final int REVEAL_PERIOD_TICKS = 3;
    private static final int REVEAL_SPIN_STEPS = 6;
    private static final int REVEAL_PAUSE_STEPS = 4;

    /**
     * Presentation only: the draw already happened silently in {@link #startMatch()}. Reveals the drawn
     * random modifiers one at a time after the freeze; default modifiers are never shown.
     */
    void scheduleModifyReveal(int startupId) {
        List<Modify> drawn = matchModifies.stream()
                .filter(modify -> modify.kind() == Modify.Kind.RANDOM)
                .toList();
        List<Modify> pool = plugin.modifyManager.randomPool();
        new BukkitRunnable() {
            @Override
            public void run() {
                if (!isCurrentStartup(startupId)) {
                    return;
                }
                if (drawn.isEmpty()) {
                    broadcastModifySummary(drawn);
                    return;
                }
                List<Modify> previews = pool.isEmpty() ? drawn : pool;
                new BukkitRunnable() {
                    private int index;
                    private int step;
                    private boolean revealed;

                    @Override
                    public void run() {
                        if (!isCurrentStartup(startupId)) {
                            cancel();
                            return;
                        }
                        if (index >= drawn.size()) {
                            cancel();
                            broadcastModifySummary(drawn);
                            return;
                        }
                        Modify current = drawn.get(index);
                        if (!revealed) {
                            if (step < REVEAL_SPIN_STEPS) {
                                Modify preview = previews.get(ThreadLocalRandom.current().nextInt(previews.size()));
                                showRevealTitle(plugin.i18n.tr("modify.reveal.rolling",
                                        plugin.i18n.trPlain(preview.nameKey())), false);
                                playRevealSound(Sound.UI_BUTTON_CLICK, 0.4F, 0.8F + step * 0.1F);
                                step++;
                                return;
                            }
                            showRevealTitle(plugin.i18n.tr("modify.reveal.title",
                                    plugin.i18n.trPlain(current.nameKey())), true);
                            playRevealSound(Sound.ENTITY_PLAYER_LEVELUP, 0.5F, 1.4F);
                            revealed = true;
                            step = 0;
                            return;
                        }
                        if (step < REVEAL_PAUSE_STEPS) {
                            step++;
                            return;
                        }
                        index++;
                        step = 0;
                        revealed = false;
                    }
                }.runTaskTimer(plugin, 0L, REVEAL_PERIOD_TICKS);
            }
        }.runTaskLater(plugin, 200L);
    }

    private void showRevealTitle(Component title, boolean hold) {
        Title.Times times = hold
                ? Title.Times.times(Duration.ZERO, Duration.ofMillis(600), Duration.ofMillis(100))
                : Title.Times.times(Duration.ZERO, Duration.ofMillis(250), Duration.ZERO);
        for (Player player : Bukkit.getOnlinePlayers()) {
            player.showTitle(Title.title(title, Component.empty(), times));
        }
    }

    private void playRevealSound(Sound sound, float volume, float pitch) {
        for (Player player : Bukkit.getOnlinePlayers()) {
            player.playSound(player.getLocation(), sound, volume, pitch);
        }
    }

    /** Chat summary: dividers above and below, then one indented line per drawn random modifier. */
    private void broadcastModifySummary(List<Modify> drawn) {
        Bukkit.broadcast(plugin.i18n.tr("modify.reveal.divider"));
        if (drawn.isEmpty()) {
            Bukkit.broadcast(plugin.i18n.tr("modify.reveal.empty"));
        } else {
            Bukkit.broadcast(plugin.i18n.tr("modify.reveal.header", drawn.size()));
            for (Modify modify : drawn) {
                Bukkit.broadcast(plugin.i18n.tr("modify.reveal.entry",
                        plugin.i18n.trPlain(modify.nameKey()),
                        plugin.i18n.trPlain(modify.descriptionKey())));
            }
        }
        Bukkit.broadcast(plugin.i18n.tr("modify.reveal.divider"));
    }

    public int getStartupId() {
        return startupId;
    }

    /** True when {@code id} still belongs to the running grace start. */
    public boolean isCurrentStartup(int id) {
        return startupId == id && currentPhase == GamePhase.GRACE_PERIOD && plugin.isEnabled();
    }

    /** Marks the given participants as waiting for their first placement in this match. */
    public void beginPendingPlacements() {
        pendingPlacements.clear();
        pendingPlacements.addAll(participants);
    }

    /** The player is now verifiably inside the match world. */
    public void markPlaced(UUID uuid) {
        pendingPlacements.remove(uuid);
    }

    public boolean isPendingPlacement(UUID uuid) {
        return pendingPlacements.contains(uuid);
    }

    /** The spawn chunks are loaded; the freeze starts now for the next 200 ticks. */
    public void markPrepared() {
        waitingUntilTick = matchElapsedTicks + 200;
    }

    public void beginGracePeriod() {
        currentPhase = GamePhase.GRACE_PERIOD;
        startupId++;
        waitingUntilTick = Integer.MAX_VALUE;
        ticksLeft = plugin.getConfig().getInt("grace_period_time", 18000);
        phaseDuration = ticksLeft;
        GracePeriod.start(this);
    }

    /**
     * Creates the next match world during the lobby wait and starts loading its spawn chunks, so the
     * match start only has to spread players. Only acts in WAITING/COUNTDOWN.
     */
    public void prepareNextMatchWorld() {
        if (currentPhase != GamePhase.WAITING && currentPhase != GamePhase.COUNTDOWN) {
            return;
        }
        try {
            matchWorldManager.prepare(matchId + 1);
        } catch (RuntimeException e) {
            plugin.console(Level.SEVERE, plugin.i18n.trText("console.match_worlds_failed", e.getMessage()));
            matchWorldManager.delete();
        }
    }

    private void beginPvp() {
        currentPhase = GamePhase.PVP;
        ticksLeft = plugin.getConfig().getInt("pvp_time", 30000);
        phaseDuration = ticksLeft;
        PVPPeriod.start(this);
    }

    private void beginDeathmatch() {
        currentPhase = GamePhase.DEATHMATCH;
        ticksLeft = plugin.getConfig().getInt("deathmatch_time", 18000);
        phaseDuration = ticksLeft;
        DeathmatchPeriod.start(this);
    }

    /** Debug command: jumps to a match phase without replaying the phases before it. */
    public void debugEnterPhase(GamePhase phase) {
        switch (phase) {
            case GRACE_PERIOD -> beginGracePeriod();
            case PVP -> beginPvp();
            case DEATHMATCH -> beginDeathmatch();
            default -> throw new IllegalArgumentException("Not a match phase: " + phase);
        }
    }

    /** Admin stop. Skips to the ending phase without a winner. */
    public void stop() {
        if (currentPhase.isRunning() && currentPhase != GamePhase.ENDING) {
            enterEnding(null);
        }
    }

    public void enterEnding(List<UUID> winners) {
        if (currentPhase == GamePhase.ENDING || !currentPhase.isRunning()) {
            return;
        }
        List<UUID> winnerList = winners == null ? List.of() : List.copyOf(winners);
        currentPhase = GamePhase.ENDING;
        pendingPlacements.clear();
        DeathmatchPeriod.reset();
        ticksLeft = plugin.getConfig().getInt("ending_time", 300);
        phaseDuration = ticksLeft;
        winnerName = winnerList.isEmpty() ? null : winnerNames(winnerList);

        if (!winnerList.isEmpty()) {
            for (UUID winner : winnerList) {
                Player winnerPlayer = Bukkit.getPlayer(winner);
                if (winnerPlayer == null) {
                    continue;
                }
                winnerPlayer.showTitle(Title.title(plugin.i18n.tr("game.you_won"), Component.empty(),
                        Title.Times.times(Duration.ZERO, Duration.ofSeconds(4), Duration.ofSeconds(1))));
                winnerPlayer.playSound(winnerPlayer.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 1.0F, 1.0F);
            }
            Bukkit.broadcast(plugin.i18n.tr("game.winner", winnerName));
        } else {
            Bukkit.broadcast(plugin.i18n.tr("game.no_winner"));
        }

        Map<UUID, Double> deltas = new java.util.HashMap<>();
        if (!winnerList.isEmpty() && isActive(Modify.DYNAMIC_BALANCE) && ratedPlayers != null) {
            deltas = settleRatings(winnerList);
        }
        plugin.statsManager.endMatch(winnerList, deltas);
        startFireworks();
    }

    /**
     * Each winner is rated against every other rated participant; a team win therefore counts once per member.
     * Losers are already eliminated when the match ends, so elimination must not filter them out.
     */
    private Map<UUID, Double> settleRatings(List<UUID> winnerUuids) {
        Map<UUID, Double> deltas = new java.util.HashMap<>();
        List<Player> losers = new ArrayList<>();
        for (Player player : ratedPlayers) {
            if (player.isOnline() && !winnerUuids.contains(player.getUniqueId())) {
                losers.add(player);
            }
        }
        for (UUID winnerUuid : winnerUuids) {
            Player winner = Bukkit.getPlayer(winnerUuid);
            if (winner == null) {
                continue;
            }
            if (losers.isEmpty()) {
                continue;
            }
            Map<Player, Double> result = plugin.ratingManager.processGame(winner, losers.toArray(new Player[0]));
            for (Map.Entry<Player, Double> entry : result.entrySet()) {
                deltas.merge(entry.getKey().getUniqueId(), entry.getValue(), Double::sum);
            }
        }
        for (Map.Entry<UUID, Double> entry : deltas.entrySet()) {
            Player player = Bukkit.getPlayer(entry.getKey());
            if (player == null) {
                continue;
            }
            double delta = entry.getValue();
            double newRating = plugin.ratingManager.getDisplayedRating(entry.getKey());
            Bukkit.broadcast(plugin.i18n.tr("rating.update",
                    player.getName(),
                    String.format("%.0f", newRating),
                    String.format("%s%.0f", delta >= 0 ? "+" : "", delta)));
        }
        return deltas;
    }

    private String winnerNames(List<UUID> winners) {
        List<String> names = new ArrayList<>(winners.size());
        for (UUID winner : winners) {
            names.add(nameOf(winner));
        }
        return String.join(", ", names);
    }

    /** The bossbar is a long-lived object, so departed players must be detached from it. */
    public void removeBossBarViewer(Player player) {
        bossBar.removeViewer(player);
    }

    private void startFireworks() {
        new BukkitRunnable() {
            int runs = 0;

            public void run() {
                if (currentPhase != GamePhase.ENDING || runs++ >= 15) {
                    cancel();
                    return;
                }
                World world = getOverworld();
                if (world == null) {
                    cancel();
                    return;
                }
                for (Player player : world.getPlayers()) {
                    Location location = player.getLocation().add(
                            (Math.random() - 0.5) * 6, 2 + Math.random() * 2, (Math.random() - 0.5) * 6);
                    Firework firework = world.spawn(location, Firework.class);
                    FireworkMeta meta = firework.getFireworkMeta();
                    meta.setPower(1);
                    meta.addEffect(org.bukkit.FireworkEffect.builder()
                            .withColor(org.bukkit.Color.fromRGB((int) (Math.random() * 0xFFFFFF)))
                            .with(org.bukkit.FireworkEffect.Type.BALL)
                            .withTrail()
                            .build());
                    firework.setFireworkMeta(meta);
                }
            }
        }.runTaskTimer(plugin, 0L, 20L);
    }

    /** Teleports everyone back and removes the match worlds. */
    public void returnToLobby() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            plugin.modifyManager.clearPlayer(player);
            lobbyManager.sendToLobby(player);
            player.sendMessage(plugin.i18n.tr("lobby.welcome"));
        }
        plugin.lootChests.clearAll();
        offlineBodies.clearAll();
        if (plugin.getGoldenLeaves() != null) {
            plugin.getGoldenLeaves().clear();
        }
        matchWorldManager.delete();
        plugin.modifyManager.clearMatch();

        pendingPlacements.clear();
        matchModifies = List.of();
        waitingUntilTick = -1;
        participants.clear();
        publishParticipants();
        if (plugin.teamManager != null) {
            plugin.teamManager.clearMatch();
        }
        eliminated.clear();
        activeModifies.clear();
        ratedPlayers = null;
        winnerName = null;
        // The lobby choice lives for the whole match, so it is dropped only when the match ends.
        getPreGameManager().resetKits();
        currentPhase = GamePhase.WAITING;
        ticksLeft = -1;
        phaseDuration = 0;
        matchElapsedTicks = 0;
        queueManager.reset();
        prepareNextMatchWorld();
    }

    public void enterCountdown(int seconds) {
        currentPhase = GamePhase.COUNTDOWN;
        ticksLeft = Math.max(1, seconds * 20);
        phaseDuration = ticksLeft;
    }

    public void cancelCountdown() {
        currentPhase = GamePhase.WAITING;
        ticksLeft = -1;
        phaseDuration = 0;
    }

    public void setCountdownSeconds(int seconds) {
        if (currentPhase == GamePhase.COUNTDOWN) {
            ticksLeft = Math.max(1, seconds * 20);
        }
    }

    /** Admin /uhcstart. Ignores the queue minimum and the countdown. */
    public boolean forceStart() {
        if (currentPhase.isRunning()) {
            return false;
        }
        return startMatch();
    }

    // ---------------------------------------------------------------- winner

    private void checkWinner() {
        if (!plugin.getConfig().getBoolean("winner_check", true)) {
            return;
        }
        if (participants.size() < 2) {
            return;
        }
        List<Player> alive = getAlivePlayers();
        // A disconnected participant keeps their body in the world; the match is not over while it stands.
        if (alive.size() < getAliveCount()) {
            return;
        }
        List<List<Player>> groups = plugin.teamManager == null
                ? GameUtils.singleGroups(alive)
                : plugin.teamManager.aliveGroups(alive);
        if (groups.size() > 1) {
            return;
        }
        if (groups.isEmpty()) {
            enterEnding(null);
            return;
        }
        List<UUID> winners = new ArrayList<>(groups.get(0).size());
        for (Player player : groups.get(0)) {
            winners.add(player.getUniqueId());
        }
        enterEnding(winners);
    }

    public void checkWinnerNow() {
        checkWinner();
    }

    public int getAliveCount() {
        return Math.max(0, participants.size() - eliminated.size());
    }

    public List<Player> getAlivePlayers() {
        List<Player> result = new ArrayList<>();
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (isParticipant(player.getUniqueId()) && !isEliminated(player.getUniqueId())) {
                result.add(player);
            }
        }
        return result;
    }

    public boolean isActive(Modify modify) {
        return activeModifies.contains(modify);
    }

    public Set<Modify> getActiveModifies() {
        return Collections.unmodifiableSet(activeModifies);
    }

    public boolean isParticipant(UUID uuid) {
        return participants.contains(uuid);
    }

    /** Thread-safe participant check for asynchronous callers. */
    public boolean isParticipantAsync(UUID uuid) {
        return participantSnapshot.contains(uuid);
    }

    private void publishParticipants() {
        participantSnapshot = Set.copyOf(participants);
    }

    public boolean isEliminated(UUID uuid) {
        return eliminated.contains(uuid);
    }

    public Set<UUID> getParticipants() {
        return Collections.unmodifiableSet(participants);
    }

    public int getMatchElapsedTicks() {
        return matchElapsedTicks;
    }

    public String getWinnerName() {
        return winnerName;
    }

    /** Marks a participant as out of the match. Eliminated players watch as spectators. */
    public void eliminate(UUID uuid) {
        eliminated.add(uuid);
        pendingPlacements.remove(uuid);
        Player player = Bukkit.getPlayer(uuid);
        if (player != null && player.isOnline()) {
            player.setGameMode(GameMode.SPECTATOR);
            player.sendMessage(plugin.i18n.tr("spectator.hint"));
            plugin.spectatorMenu.refresh(player);
            plugin.spectatorMenu.refreshAll();
        }
    }

    /** Puts a reconnecting participant back into the match. */
    public void handleRejoin(Player player) {
        UUID uuid = player.getUniqueId();
        if (isEliminated(uuid)) {
            // The body died or expired: the loot is gone, so the saved inventory must not come back.
            player.getInventory().clear();
            player.setGameMode(GameMode.SPECTATOR);
            plugin.spectatorMenu.refresh(player);
            return;
        }
        if (isPendingPlacement(uuid)) {
            placePendingRejoin(player);
            return;
        }
        boolean hadBody = offlineBodies.restore(player);
        if (!hadBody) {
            player.getInventory().clear();
            player.setGameMode(GameMode.SPECTATOR);
            plugin.spectatorMenu.refresh(player);
            return;
        }
        plugin.modifyManager.applyPlayerStart(this, player);
        player.sendMessage(plugin.i18n.tr("join.reconnect"));
    }

    /** A participant reconnected before the spread placed them; put them in the match instead of spectating. */
    private void placePendingRejoin(Player player) {
        World world = getOverworld();
        if (world != null) {
            player.teleport(world.getSpawnLocation());
            if (currentPhase == GamePhase.GRACE_PERIOD) {
                GracePeriod.applyGraceStart(this, player);
            } else {
                player.setGameMode(GameMode.SURVIVAL);
            }
            plugin.modifyManager.applyPlayerStart(this, player);
        }
        markPlaced(player.getUniqueId());
        player.sendMessage(plugin.i18n.tr("join.reconnect"));
    }

    private String nameOf(UUID uuid) {
        String name = Bukkit.getOfflinePlayer(uuid).getName();
        return name == null ? uuid.toString() : name;
    }

    // -------------------------------------------------------------- bossbar

    private void updateBossBar() {
        if (currentPhase == GamePhase.GRACE_PERIOD && matchElapsedTicks < waitingUntilTick) {
            bossBar.name(plugin.i18n.tr("bossbar.match_waiting"));
        } else {
            bossBar.name(bossBarTitle());
        }
        switch (currentPhase) {
            case WAITING -> bossBar.progress(0.0F);
            case COUNTDOWN, GRACE_PERIOD, PVP, DEATHMATCH, ENDING -> {
                int totalSeconds = Math.max(1, (int) ((phaseDuration + 19L) / 20L));
                int steps = totalSeconds <= 10 ? 10 : totalSeconds;
                int remainingSeconds = Math.max(0, (ticksLeft + 19) / 20);
                long scaled = (long) remainingSeconds * steps;
                int remainingSteps = (int) Math.min(steps, (scaled + totalSeconds - 1) / totalSeconds);
                remainingSteps = Math.max(0, remainingSteps);
                bossBar.progress((float) remainingSteps / steps);
            }
        }
        bossBar.color(switch (currentPhase) {
            case WAITING -> BossBar.Color.WHITE;
            case COUNTDOWN, GRACE_PERIOD -> BossBar.Color.GREEN;
            case PVP -> BossBar.Color.YELLOW;
            case DEATHMATCH -> BossBar.Color.RED;
            case ENDING -> BossBar.Color.YELLOW;
        });
    }

    /** Attaches one player to the long-lived bossbar. Called on join, so the tick loop never scans players. */
    public void showBossBar(Player player) {
        bossBar.addViewer(player);
    }

    /** Current bossbar title; also used by {@code /uhc debug bossbar}. */
    public Component bossBarTitle() {
        if (currentPhase == GamePhase.WAITING) {
            return plugin.i18n.tr("bossbar.waiting",
                    queueManager.queueSize(), queueManager.maxPlayers());
        }
        if (currentPhase == GamePhase.COUNTDOWN) {
            return plugin.i18n.tr("bossbar.countdown", formatTime(countdownSeconds()));
        }
        if (currentPhase == GamePhase.GRACE_PERIOD) {
            return plugin.i18n.tr("bossbar.grace", formatTime((ticksLeft + 19) / 20));
        }
        String key = switch (currentPhase) {
            case PVP -> "bossbar.pvp";
            case DEATHMATCH -> "bossbar.deathmatch";
            default -> "bossbar.ending";
        };
        return plugin.i18n.tr(key, formatTime((ticksLeft + 19) / 20));
    }

    /** Whole seconds left in the countdown, rounded up so the title starts at the configured value. */
    private int countdownSeconds() {
        return Math.max(0, (ticksLeft + 19) / 20);
    }

    /** {@code mm:ss}, used by the bossbar title and the scoreboard placeholder. */
    public static String formatTime(int seconds) {
        return String.format("%d:%02d", seconds / 60, seconds % 60);
    }

    public String getMessageLine1() {
        return switch (currentPhase) {
            case WAITING -> plugin.i18n.trPlain("bossbar.waiting", queueManager.queueSize(), queueManager.maxPlayers());
            case COUNTDOWN -> plugin.i18n.trPlain("bossbar.countdown",
                    ChatTimes.format(Math.max(0, ticksLeft / 20)), queueManager.queueSize(), queueManager.maxPlayers());
            case GRACE_PERIOD -> plugin.i18n.trPlain("bossbar.grace");
            case PVP -> plugin.i18n.trPlain("bossbar.pvp");
            case DEATHMATCH -> plugin.i18n.trPlain("bossbar.deathmatch");
            case ENDING -> plugin.i18n.trPlain("bossbar.ending");
        };
    }

    public String getMessageLine2() {
        if (currentPhase == GamePhase.WAITING || ticksLeft < 0) {
            return "";
        }
        return formatTime((ticksLeft + 19) / 20);
    }

    public void extend(int seconds) {
        ticksLeft += seconds * 20;
    }
}
