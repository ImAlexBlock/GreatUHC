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
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/**
 * The "team system" GUI: one head per other lobby player, plus the viewer's own team summary.
 *
 * <p>Rendered from the viewer's perspective on every open, so a head's colour always states the relationship
 * between the viewer and that player.
 */
public final class TeamMenu implements Listener {

    private static final int SIZE = 54;
    private static final int PAGE_SIZE = 45;
    private static final int SLOT_PREV = 45;
    private static final int SLOT_LEAVE = 48;
    private static final int SLOT_SUMMARY = 49;
    private static final int SLOT_NEXT = 53;

    private final GreatUHCMain plugin;
    private final NamespacedKey targetKey = new NamespacedKey("uhc", "team_target");

    public TeamMenu(GreatUHCMain plugin) {
        this.plugin = plugin;
    }

    private TeamManager teams() {
        return plugin.teamManager;
    }

    public void open(Player player) {
        Holder holder = new Holder();
        holder.page = 0;
        Inventory inventory = Bukkit.createInventory(holder, SIZE, plugin.i18n.tr("team.menu.title"));
        holder.inventory = inventory;
        render(player, holder);
        player.openInventory(inventory);
    }

    /** Re-renders every open team menu in place, so the viewers keep their page. */
    public void refreshOpen() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (player.getOpenInventory().getTopInventory().getHolder() instanceof Holder holder) {
                render(player, holder);
            }
        }
    }

    // ------------------------------------------------------------------ render

    private void render(Player viewer, Holder holder) {
        Inventory inventory = holder.inventory;
        inventory.clear();
        List<Player> targets = visibleTargets(viewer);
        int pages = Math.max(1, (targets.size() + PAGE_SIZE - 1) / PAGE_SIZE);
        holder.page = Math.max(0, Math.min(holder.page, pages - 1));
        int start = holder.page * PAGE_SIZE;
        for (int i = 0; i < PAGE_SIZE && start + i < targets.size(); i++) {
            inventory.setItem(i, head(viewer, targets.get(start + i)));
        }

        for (int slot = PAGE_SIZE; slot < SIZE; slot++) {
            inventory.setItem(slot, filler());
        }
        if (holder.page > 0) {
            inventory.setItem(SLOT_PREV, button(Material.ARROW, plugin.i18n.tr("team.menu.prev")));
        }
        if (holder.page < pages - 1) {
            inventory.setItem(SLOT_NEXT, button(Material.ARROW, plugin.i18n.tr("team.menu.next")));
        }
        if (teams().lobbyTeamOf(viewer.getUniqueId()) != null) {
            inventory.setItem(SLOT_LEAVE, button(Material.BARRIER, plugin.i18n.tr("team.menu.leave")));
        }
        inventory.setItem(SLOT_SUMMARY, summary(viewer));
    }

    /** Every other lobby player, teammates and pending invites first. */
    private List<Player> visibleTargets(Player viewer) {
        UUID viewerId = viewer.getUniqueId();
        Team mine = teams().lobbyTeamOf(viewerId);
        List<Player> targets = new ArrayList<>();
        for (Player other : Bukkit.getOnlinePlayers()) {
            if (other.getUniqueId().equals(viewerId)) {
                continue;
            }
            if (!plugin.gameManager.getLobbyManager().isLobby(other)) {
                continue;
            }
            targets.add(other);
        }
        targets.sort(Comparator
                .comparingInt((Player other) -> rank(viewerId, mine, other))
                .thenComparing(Player::getName, String.CASE_INSENSITIVE_ORDER));
        return targets;
    }

    private int rank(UUID viewerId, Team mine, Player other) {
        UUID otherId = other.getUniqueId();
        if (mine != null && mine.contains(otherId)) {
            return 0;
        }
        if (teams().inviteExpiry(otherId, viewerId) != null
                || teams().inviteExpiry(viewerId, otherId) != null) {
            return 1;
        }
        return 2;
    }

    private ItemStack head(Player viewer, Player target) {
        ItemStack item = new ItemStack(Material.PLAYER_HEAD);
        SkullMeta meta = (SkullMeta) item.getItemMeta();
        meta.setOwningPlayer(target);
        TeamManager teams = teams();
        UUID viewerId = viewer.getUniqueId();
        UUID targetId = target.getUniqueId();
        Team mine = teams.lobbyTeamOf(viewerId);
        List<Component> lore = new ArrayList<>();
        Component status;
        NamedTextColor color;
        if (mine != null && mine.contains(targetId)) {
            status = plugin.i18n.tr("team.menu.status.mate");
            color = NamedTextColor.GREEN;
            if (viewerId.equals(mine.leader())) {
                lore.add(plugin.i18n.tr("team.menu.hint.kick"));
            }
        } else if (teams.inviteExpiry(targetId, viewerId) != null) {
            status = plugin.i18n.tr("team.menu.status.invited_you");
            color = NamedTextColor.YELLOW;
            lore.add(plugin.i18n.tr("team.menu.hint.accept_deny"));
        } else if (teams.inviteExpiry(viewerId, targetId) != null) {
            long millis = teams.inviteExpiry(viewerId, targetId);
            status = plugin.i18n.tr("team.menu.status.pending", (millis + 999) / 1000);
            color = NamedTextColor.YELLOW;
        } else {
            Team other = teams.lobbyTeamOf(targetId);
            if (other != null) {
                status = plugin.i18n.tr("team.menu.status.other_team", other.size());
                color = NamedTextColor.RED;
            } else {
                status = plugin.i18n.tr("team.menu.status.solo");
                color = NamedTextColor.RED;
                TeamManager.InviteCheck check = teams.checkInvite(viewer, target);
                if (check == TeamManager.InviteCheck.OK) {
                    lore.add(plugin.i18n.tr("team.menu.hint.invite"));
                } else {
                    lore.add(plugin.i18n.tr("team.menu.hint.cannot." + check.name().toLowerCase()));
                }
            }
        }
        meta.displayName(Component.text(target.getName(), color).decoration(TextDecoration.ITALIC, false)
                .append(Component.text(" · ", NamedTextColor.DARK_GRAY))
                .append(status));
        meta.lore(lore);
        meta.getPersistentDataContainer().set(targetKey, PersistentDataType.STRING, targetId.toString());
        item.setItemMeta(meta);
        return item;
    }

    private ItemStack summary(Player viewer) {
        ItemStack item = new ItemStack(Material.BOOK);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(plugin.i18n.tr("team.menu.summary.name").decoration(TextDecoration.ITALIC, false));
        int online = Bukkit.getOnlinePlayers().size();
        int limit = teams().maxTeamSize(online);
        List<Component> lore = new ArrayList<>();
        Team mine = teams().lobbyTeamOf(viewer.getUniqueId());
        int size = mine == null ? 1 : mine.size();
        lore.add(plugin.i18n.tr("team.menu.summary.limit", size, limit));
        if (limit == 1) {
            lore.add(plugin.i18n.tr("team.menu.summary.requirement",
                    plugin.getConfig().getInt("team.min_players", 4)));
        }
        if (mine != null) {
            for (UUID member : mine.members) {
                Component line = plugin.i18n.tr("team.menu.summary.member", TeamManager.nameOf(member));
                if (member.equals(mine.leader())) {
                    line = line.append(plugin.i18n.tr("team.menu.summary.leader"));
                }
                lore.add(line);
            }
        }
        meta.lore(lore);
        item.setItemMeta(meta);
        return item;
    }

    private static ItemStack filler() {
        ItemStack item = new ItemStack(Material.GRAY_STAINED_GLASS_PANE);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(Component.empty());
        item.setItemMeta(meta);
        return item;
    }

    private static ItemStack button(Material material, Component name) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(name.decoration(TextDecoration.ITALIC, false));
        item.setItemMeta(meta);
        return item;
    }

    // ------------------------------------------------------------------- click

    @EventHandler()
    public void onClick(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof Holder holder)) {
            return;
        }
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player viewer)) {
            return;
        }
        int slot = event.getRawSlot();
        if (slot < 0 || slot >= SIZE) {
            return;
        }
        if (slot == SLOT_PREV) {
            if (holder.page > 0) {
                holder.page--;
                render(viewer, holder);
            }
            return;
        }
        if (slot == SLOT_NEXT) {
            holder.page++;
            render(viewer, holder);
            return;
        }
        if (slot == SLOT_LEAVE) {
            teams().leave(viewer);
            return;
        }
        if (slot >= PAGE_SIZE) {
            return;
        }
        ItemStack clicked = event.getCurrentItem();
        if (clicked == null) {
            return;
        }
        ItemMeta meta = clicked.getItemMeta();
        if (meta == null) {
            return;
        }
        String raw = meta.getPersistentDataContainer().get(targetKey, PersistentDataType.STRING);
        if (raw == null) {
            return;
        }
        UUID targetId;
        try {
            targetId = UUID.fromString(raw);
        } catch (IllegalArgumentException e) {
            return;
        }
        Player target = Bukkit.getPlayer(targetId);
        if (target == null) {
            return;
        }
        UUID viewerId = viewer.getUniqueId();
        boolean rightClick = event.getClick() == org.bukkit.event.inventory.ClickType.RIGHT;
        Team mine = teams().lobbyTeamOf(viewerId);
        if (teams().inviteExpiry(targetId, viewerId) != null) {
            if (rightClick) {
                teams().deny(viewer, targetId);
            } else {
                teams().accept(viewer, targetId);
                playClick(viewer);
            }
            return;
        }
        if (mine != null && mine.contains(targetId)) {
            if (rightClick && viewerId.equals(mine.leader())) {
                teams().kick(viewer, targetId);
            }
            return;
        }
        if (!rightClick && teams().checkInvite(viewer, target) == TeamManager.InviteCheck.OK) {
            teams().invite(viewer, target);
            playClick(viewer);
        }
    }

    private static void playClick(Player player) {
        player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.6F, 1.4F);
    }

    @EventHandler()
    public void onDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof Holder) {
            event.setCancelled(true);
        }
    }

    /** A stable owner lets the menu survive title changes from /uhc reload. */
    private static final class Holder implements InventoryHolder {
        private Inventory inventory;
        private int page;

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }
}
