package io.github.greatericontop.greatuhc.team;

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
import io.github.greatericontop.greatuhc.game.GamePhase;
import io.github.greatericontop.greatuhc.game.LobbyManager;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.scoreboard.Scoreboard;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.logging.Level;

/**
 * Lobby teams, match teams and everything that depends on them.
 *
 * <p>Lobby teams live only while the phase is lobby ({@code WAITING}/{@code COUNTDOWN}); they are frozen into
 * match teams by {@link #freeze(List)} at the match start and dropped with the match. Every mutation bumps
 * {@link #version()} so the sidebar and the open team menu know when to re-render.
 *
 * <p>All state is main-thread only.
 */
public class TeamManager implements Listener {

    /** Why an invite cannot be sent; the enum name also selects the message key. */
    public enum InviteCheck {
        OK, NOT_LOBBY, TEAMS_DISABLED, SELF, TARGET_TEAMED, TEAM_FULL, ALREADY_INVITED
    }

    private final GreatUHCMain plugin;

    /** Only teams with at least two members; a solo lobby player has no entry. */
    private final Map<UUID, Team> lobbyTeams = new HashMap<>();
    /** target -> inviter -> expiry millis. */
    private final Map<UUID, Map<UUID, Long>> invites = new HashMap<>();
    private final Map<UUID, Team> matchTeams = new HashMap<>();
    private List<Team> matchTeamList = new ArrayList<>();
    private boolean teamMatch = false;
    private int version = 0;

    public TeamManager(GreatUHCMain plugin) {
        this.plugin = plugin;
    }

    public void registerRunnable() {
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 20L, 20L);
    }

    // ------------------------------------------------------------------- config

    public boolean isTeamMode() {
        String mode = plugin.getConfig().getString("team.mode", "solo");
        return mode != null && mode.equalsIgnoreCase("team")
                && plugin.getConfig().getBoolean("scoreboard.enabled", true);
    }

    public int maxTeamSize(int players) {
        return TeamRules.maxTeamSize(players,
                plugin.getConfig().getInt("team.min_players", 4),
                plugin.getConfig().getInt("team.max_size", 3));
    }

    public int inviteExpireSeconds() {
        return Math.max(1, plugin.getConfig().getInt("team.invite_expire_seconds", 60));
    }

    // ------------------------------------------------------------------ invites

    public InviteCheck checkInvite(Player inviter, Player target) {
        LobbyManager lobby = plugin.gameManager.getLobbyManager();
        if (!lobby.isLobby(inviter) || !lobby.isLobby(target)) {
            return InviteCheck.NOT_LOBBY;
        }
        int online = Bukkit.getOnlinePlayers().size();
        if (!isTeamMode() || maxTeamSize(online) == 1) {
            return InviteCheck.TEAMS_DISABLED;
        }
        if (inviter.getUniqueId().equals(target.getUniqueId())) {
            return InviteCheck.SELF;
        }
        if (lobbyTeams.containsKey(target.getUniqueId())) {
            return InviteCheck.TARGET_TEAMED;
        }
        Team team = lobbyTeams.get(inviter.getUniqueId());
        int size = team == null ? 1 : team.size();
        if (size + 1 > maxTeamSize(online)) {
            return InviteCheck.TEAM_FULL;
        }
        if (pendingInvite(inviter.getUniqueId(), target.getUniqueId()) != null) {
            return InviteCheck.ALREADY_INVITED;
        }
        return InviteCheck.OK;
    }

    /** Expiry of a live inviter->target invite, or null when there is none or it expired. */
    private Long pendingInvite(UUID inviter, UUID target) {
        Map<UUID, Long> incoming = invites.get(target);
        if (incoming == null) {
            return null;
        }
        Long expiry = incoming.get(inviter);
        if (expiry == null) {
            return null;
        }
        if (expiry < System.currentTimeMillis()) {
            incoming.remove(inviter);
            if (incoming.isEmpty()) {
                invites.remove(target);
            }
            return null;
        }
        return expiry;
    }

    public void invite(Player inviter, Player target) {
        InviteCheck check = checkInvite(inviter, target);
        if (check != InviteCheck.OK) {
            inviter.sendMessage(plugin.i18n.tr("team.invite.fail." + check.name().toLowerCase()));
            return;
        }
        long expiry = System.currentTimeMillis() + inviteExpireSeconds() * 1000L;
        invites.computeIfAbsent(target.getUniqueId(), key -> new HashMap<>())
                .put(inviter.getUniqueId(), expiry);
        inviter.sendMessage(plugin.i18n.tr("team.invite.sent", target.getName()));
        target.sendMessage(plugin.i18n.tr("team.invite.received",
                inviter.getName(), inviter.getName(), inviter.getName()));
        touch();
    }

    public void accept(Player target, UUID inviterId) {
        UUID targetId = target.getUniqueId();
        Long expiry = pendingInvite(inviterId, targetId);
        if (expiry == null) {
            target.sendMessage(plugin.i18n.tr("team.accept.expired"));
            return;
        }
        Player inviter = Bukkit.getPlayer(inviterId);
        if (inviter == null || !inviter.isOnline()
                || !plugin.gameManager.getLobbyManager().isLobby(inviter)) {
            target.sendMessage(plugin.i18n.tr("team.accept.gone"));
            return;
        }
        if (lobbyTeams.containsKey(targetId)) {
            target.sendMessage(plugin.i18n.tr("team.accept.already"));
            return;
        }
        int online = Bukkit.getOnlinePlayers().size();
        Team team = lobbyTeams.get(inviterId);
        int size = team == null ? 1 : team.size();
        if (size + 1 > maxTeamSize(online)) {
            target.sendMessage(plugin.i18n.tr("team.invite.fail.team_full"));
            return;
        }
        if (team == null) {
            team = new Team();
            team.members.add(inviterId);
            lobbyTeams.put(inviterId, team);
        }
        team.members.add(targetId);
        lobbyTeams.put(targetId, team);
        invites.remove(targetId);
        for (UUID member : team.members) {
            Player online1 = Bukkit.getPlayer(member);
            if (online1 != null) {
                online1.sendMessage(plugin.i18n.tr("team.joined", target.getName()));
            }
        }
        touch();
    }

    public void deny(Player target, UUID inviterId) {
        Map<UUID, Long> incoming = invites.get(target.getUniqueId());
        if (incoming == null || incoming.remove(inviterId) == null) {
            target.sendMessage(plugin.i18n.tr("team.accept.expired"));
            return;
        }
        if (incoming.isEmpty()) {
            invites.remove(target.getUniqueId());
        }
        target.sendMessage(plugin.i18n.tr("team.deny.done"));
        Player inviter = Bukkit.getPlayer(inviterId);
        if (inviter != null) {
            inviter.sendMessage(plugin.i18n.tr("team.deny.received", target.getName()));
        }
        touch();
    }

    // --------------------------------------------------------------- team edits

    public void leave(Player player) {
        Team team = lobbyTeams.get(player.getUniqueId());
        if (team == null) {
            player.sendMessage(plugin.i18n.tr("team.leave.none"));
            return;
        }
        removeMember(team, player.getUniqueId());
        finishRemoval(team, "team.left", player.getName());
        touch();
    }

    public void kick(Player leader, UUID victim) {
        Team team = lobbyTeams.get(leader.getUniqueId());
        if (team == null || !leader.getUniqueId().equals(team.leader())) {
            leader.sendMessage(plugin.i18n.tr("team.kick.not_leader"));
            return;
        }
        if (!team.contains(victim)) {
            leader.sendMessage(plugin.i18n.tr("team.kick.not_member"));
            return;
        }
        String name = nameOf(victim);
        removeMember(team, victim);
        finishRemoval(team, "team.kicked", name);
        Player kicked = Bukkit.getPlayer(victim);
        if (kicked != null) {
            kicked.sendMessage(plugin.i18n.tr("team.kick.you_were_kicked"));
        }
        touch();
    }

    private void removeMember(Team team, UUID uuid) {
        team.members.remove(uuid);
        lobbyTeams.remove(uuid);
    }

    /**
     * Tells the members left behind why the team changed; a team that falls to one member dissolves, so the
     * last member is told that instead of the removal itself.
     */
    private void finishRemoval(Team team, String key, Object... args) {
        if (team.size() < 2) {
            notifyTeam(team, "team.disbanded");
            disband(team);
            return;
        }
        notifyTeam(team, key, args);
    }

    /** Removes every member entry of the team; the members stay solo players. */
    private void disband(Team team) {
        for (UUID member : team.members) {
            lobbyTeams.remove(member);
        }
        team.members.clear();
    }

    /** Removes every team that is over the cap for {@code players} online players. */
    public void enforce(int players) {
        int limit = maxTeamSize(players);
        boolean mode = isTeamMode();
        for (Team team : distinctTeams()) {
            if (!mode || team.size() > limit) {
                List<UUID> members = List.copyOf(team.members);
                disband(team);
                for (UUID member : members) {
                    Player player = Bukkit.getPlayer(member);
                    if (player != null) {
                        player.sendMessage(plugin.i18n.tr("team.disbanded"));
                    }
                }
            }
        }
    }

    private List<Team> distinctTeams() {
        Set<Team> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        List<Team> result = new ArrayList<>();
        for (Team team : lobbyTeams.values()) {
            if (seen.add(team)) {
                result.add(team);
            }
        }
        return result;
    }

    private void notifyTeam(Team team, String key, Object... args) {
        for (UUID member : team.members) {
            Player player = Bukkit.getPlayer(member);
            if (player != null) {
                player.sendMessage(plugin.i18n.tr(key, args));
            }
        }
    }

    // ------------------------------------------------------------------- match

    /** Freezes the lobby teams into match teams; everyone without a team becomes a one-player team. */
    public void freeze(List<Player> starters) {
        enforce(starters.size());
        matchTeams.clear();
        matchTeamList = new ArrayList<>();
        Set<UUID> starting = new HashSet<>(starters.size());
        for (Player player : starters) {
            starting.add(player.getUniqueId());
        }
        Set<Team> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        for (Player player : starters) {
            Team lobbyTeam = lobbyTeams.get(player.getUniqueId());
            if (lobbyTeam == null || !seen.add(lobbyTeam)) {
                continue;
            }
            // A member who left the queue before the start must not stay on the match team.
            Team team = new Team();
            for (UUID member : lobbyTeam.members) {
                if (starting.contains(member)) {
                    team.members.add(member);
                }
            }
            if (team.size() > 1) {
                matchTeamList.add(team);
            }
        }
        // Everyone else starts alone: no lobby team, or a team that shrank to one player.
        Set<UUID> covered = new HashSet<>();
        for (Team team : matchTeamList) {
            covered.addAll(team.members);
        }
        for (Player player : starters) {
            if (!covered.contains(player.getUniqueId())) {
                Team solo = new Team();
                solo.members.add(player.getUniqueId());
                matchTeamList.add(solo);
            }
        }
        for (Team team : matchTeamList) {
            for (UUID member : team.members) {
                matchTeams.put(member, team);
            }
        }
        teamMatch = matchTeamList.stream().anyMatch(team -> team.size() > 1);
        lobbyTeams.clear();
        invites.clear();
        if (teamMatch) {
            for (Team team : matchTeamList) {
                if (team.size() > 1) {
                    notifyTeam(team, "team.match_start", names(team.members));
                }
            }
        }
        touch();
    }

    public void clearMatch() {
        matchTeams.clear();
        matchTeamList = new ArrayList<>();
        teamMatch = false;
        touch();
    }

    public boolean isTeamMatch() {
        return teamMatch;
    }

    /** The player's match team, or null when they play alone: a one-player group is not a team. */
    public Team matchTeamOf(UUID uuid) {
        Team team = matchTeams.get(uuid);
        return team == null || team.size() < 2 ? null : team;
    }

    public List<Team> matchTeams() {
        return Collections.unmodifiableList(matchTeamList);
    }

    /** True when both players are in the same match team; a player is never on their own team. */
    public boolean sameTeam(UUID a, UUID b) {
        if (!teamMatch || a.equals(b)) {
            return false;
        }
        Team team = matchTeams.get(a);
        return team != null && team == matchTeams.get(b);
    }

    /** Match team members except {@code self}, leader first; empty outside a team match. */
    public List<UUID> teammates(UUID self) {
        if (!teamMatch) {
            return List.of();
        }
        Team team = matchTeams.get(self);
        if (team == null) {
            return List.of();
        }
        List<UUID> result = new ArrayList<>(team.size());
        for (UUID member : team.members) {
            if (!member.equals(self)) {
                result.add(member);
            }
        }
        return result;
    }

    public Team lobbyTeamOf(UUID uuid) {
        return lobbyTeams.get(uuid);
    }

    /** Lobby invite expiry for {@code inviter} -> {@code target}, or null when none is live. */
    public Long inviteExpiry(UUID inviter, UUID target) {
        return pendingInvite(inviter, target);
    }

    public int version() {
        return version;
    }

    /**
     * Alive players grouped by match team, in {@link #matchTeams()} order.
     *
     * <p>Outside a team match every player is its own group, so callers never need a branch.
     */
    public List<List<Player>> aliveGroups(List<Player> alive) {
        List<List<Player>> groups = new ArrayList<>();
        if (!teamMatch) {
            for (Player player : alive) {
                groups.add(List.of(player));
            }
            return groups;
        }
        Set<UUID> grouped = new HashSet<>();
        for (Team team : matchTeamList) {
            List<Player> group = new ArrayList<>();
            for (Player player : alive) {
                if (team.contains(player.getUniqueId())) {
                    group.add(player);
                    grouped.add(player.getUniqueId());
                }
            }
            if (!group.isEmpty()) {
                groups.add(group);
            }
        }
        for (Player player : alive) {
            if (!grouped.contains(player.getUniqueId())) {
                groups.add(List.of(player));
            }
        }
        return groups;
    }

    // ------------------------------------------------------------------ events

    /** Bumps the version so every viewer re-renders, and refreshes the open team menus. */
    public void touch() {
        version++;
        if (plugin.teamMenu != null) {
            plugin.teamMenu.refreshOpen();
        }
    }

    public void tick() {
        long now = System.currentTimeMillis();
        boolean dropped = false;
        var targets = new ArrayList<>(invites.keySet());
        for (UUID target : targets) {
            Map<UUID, Long> incoming = invites.get(target);
            if (incoming == null) {
                continue;
            }
            boolean removed = incoming.values().removeIf(expiry -> expiry < now);
            if (incoming.isEmpty()) {
                invites.remove(target);
                removed = true;
            }
            dropped |= removed;
        }
        if (dropped) {
            touch();
        }
    }

    public void onJoin(Player player) {
        touch();
    }

    public void onQuit(Player player) {
        UUID uuid = player.getUniqueId();
        invites.remove(uuid);
        for (Map<UUID, Long> incoming : invites.values()) {
            incoming.remove(uuid);
        }
        invites.values().removeIf(Map::isEmpty);
        Team team = lobbyTeams.get(uuid);
        if (team != null) {
            removeMember(team, uuid);
            finishRemoval(team, "team.left", player.getName());
        }
        enforce(Bukkit.getOnlinePlayers().size() - 1);
        touch();
    }

    public void onReload() {
        if (!isTeamMode()) {
            for (Team team : distinctTeams()) {
                disband(team);
            }
            invites.clear();
        }
        String mode = plugin.getConfig().getString("team.mode", "solo");
        if (mode != null && mode.equalsIgnoreCase("team")
                && !plugin.getConfig().getBoolean("scoreboard.enabled", true)) {
            plugin.console(Level.WARNING, plugin.i18n.trText("console.team_needs_sidebar"));
        }
        if (plugin.gameManager != null) {
            plugin.gameManager.getLobbyManager().refreshTeamItems();
        }
        touch();
    }

    /** Teammates cannot damage each other, by melee or by projectile. */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onDamage(EntityDamageByEntityEvent event) {
        if (!teamMatch) {
            return;
        }
        if (!(event.getEntity() instanceof Player victim)) {
            return;
        }
        Player attacker = attackerOf(event.getDamager());
        if (attacker == null || attacker.equals(victim)) {
            return;
        }
        if (sameTeam(attacker.getUniqueId(), victim.getUniqueId())) {
            event.setCancelled(true);
        }
    }

    private static Player attackerOf(Entity damager) {
        if (damager instanceof Player player) {
            return player;
        }
        if (damager instanceof Projectile projectile && projectile.getShooter() instanceof Player shooter) {
            return shooter;
        }
        return null;
    }

    /** Reports a teammate's death to the rest of the team. Called after the elimination is recorded. */
    public void onEliminated(UUID uuid, String name, Location where) {
        if (!teamMatch) {
            return;
        }
        Team team = matchTeams.get(uuid);
        if (team == null) {
            return;
        }
        for (UUID member : team.members) {
            if (member.equals(uuid)) {
                continue;
            }
            Player player = Bukkit.getPlayer(member);
            if (player != null) {
                player.sendMessage(plugin.i18n.tr("team.teammate_died", name,
                        where.getBlockX(), where.getBlockY(), where.getBlockZ()));
            }
        }
        touch();
    }

    public void chat(Player sender, String message) {
        GamePhase phase = plugin.gameManager.getCurrentPhase();
        Team team = phase.isRunning()
                ? matchTeamOf(sender.getUniqueId())
                : lobbyTeams.get(sender.getUniqueId());
        if (team == null) {
            sender.sendMessage(plugin.i18n.tr("team.chat.no_team"));
            return;
        }
        for (UUID member : team.members) {
            Player player = Bukkit.getPlayer(member);
            if (player != null) {
                player.sendMessage(plugin.i18n.tr("team.chat.format", sender.getName(), message));
            }
        }
    }

    // ------------------------------------------------------------------ colours

    /**
     * Colours the name tags of the viewer's own scoreboard: teammates green, everyone else in the match red.
     * Only the sidebar's private scoreboards are touched.
     */
    public void applyColors(Player viewer, Scoreboard scoreboard) {
        org.bukkit.scoreboard.Team allies = teamOf(scoreboard, "uhc_ally", NamedTextColor.GREEN, true);
        org.bukkit.scoreboard.Team enemies = teamOf(scoreboard, "uhc_enemy", NamedTextColor.RED, false);
        Set<String> allyNames = new HashSet<>();
        Set<String> enemyNames = new HashSet<>();
        if (teamMatch && plugin.gameManager.getCurrentPhase().isRunning()) {
            Team mine = matchTeams.get(viewer.getUniqueId());
            for (Player player : Bukkit.getOnlinePlayers()) {
                if (!plugin.gameManager.isParticipant(player.getUniqueId())) {
                    continue;
                }
                if (mine != null && mine.contains(player.getUniqueId())) {
                    allyNames.add(player.getName());
                } else {
                    enemyNames.add(player.getName());
                }
            }
        }
        sync(allies, allyNames);
        sync(enemies, enemyNames);
    }

    private static org.bukkit.scoreboard.Team teamOf(Scoreboard scoreboard, String name, NamedTextColor color,
                                                    boolean seeInvisible) {
        org.bukkit.scoreboard.Team team = scoreboard.getTeam(name);
        if (team == null) {
            team = scoreboard.registerNewTeam(name);
        }
        team.color(color);
        // Friendly fire is cancelled by TeamManager#onDamage; the team must not interfere with vanilla damage.
        team.setAllowFriendlyFire(true);
        if (seeInvisible) {
            team.setCanSeeFriendlyInvisibles(true);
        }
        return team;
    }

    private static void sync(org.bukkit.scoreboard.Team team, Set<String> desired) {
        for (String entry : new HashSet<>(team.getEntries())) {
            if (!desired.contains(entry)) {
                team.removeEntry(entry);
            }
        }
        for (String entry : desired) {
            if (!team.hasEntry(entry)) {
                team.addEntry(entry);
            }
        }
    }

    // ------------------------------------------------------------------- names

    public String names(List<UUID> members) {
        List<String> names = new ArrayList<>(members.size());
        for (UUID member : members) {
            names.add(nameOf(member));
        }
        return String.join(", ", names);
    }

    public static String nameOf(UUID uuid) {
        String name = Bukkit.getOfflinePlayer(uuid).getName();
        return name == null ? uuid.toString() : name;
    }

    /** Snapshot of the lobby teams, for the menu and the commands. */
    public Map<UUID, Team> lobbyTeams() {
        return Collections.unmodifiableMap(new LinkedHashMap<>(lobbyTeams));
    }
}
